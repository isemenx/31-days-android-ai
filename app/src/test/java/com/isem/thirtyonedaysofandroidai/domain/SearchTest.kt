package com.isem.thirtyonedaysofandroidai.domain

import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isInstanceOf
import assertk.assertions.isLessThanOrEqualTo
import assertk.assertions.isTrue
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test

class SearchTest {

    // --- chunkText ---

    @Test
    fun `a short note stays one chunk`() {
        assertThat(chunkText("  Buy milk and eggs  ")).containsExactly("Buy milk and eggs")
    }

    @Test
    fun `an empty note has no chunks`() {
        assertThat(chunkText("   ")).isEmpty()
    }

    @Test
    fun `a long text is cut at a paragraph before a sentence`() {
        val first = "a".repeat(400)
        val second = "Second paragraph. " + "b".repeat(300)
        val chunks = chunkText("$first\n\n$second", maxChars = 600)
        assertThat(chunks.first()).isEqualTo(first)
    }

    @Test
    fun `without a line break it cuts after a sentence`() {
        val text = "word ".repeat(70).trim() + ". " + "more ".repeat(80).trim()
        val chunks = chunkText(text, maxChars = 600)
        assertThat(chunks.first().endsWith(".")).isTrue()
    }

    @Test
    fun `every chunk fits the size and the overlap starts on a whole word`() {
        val text = (1..400).joinToString(" ") { "w$it" }
        for (size in CHUNK_SIZES) {
            val chunks = chunkText(text, maxChars = size)
            chunks.forEach { assertThat(it.length).isLessThanOrEqualTo(size) }
            chunks.drop(1).forEach { assertThat(it.startsWith("w")).isTrue() }
            assertThat(chunks.none { it.isEmpty() }).isTrue()
        }
    }

    @Test
    fun `a smaller size makes more chunks`() {
        val text = (1..400).joinToString(" ") { "w$it" }
        assertThat(chunkText(text, 200).size > chunkText(text, 600).size).isTrue()
        assertThat(chunkText(text, 600).size > chunkText(text, 1500).size).isTrue()
    }

    @Test
    fun `the next chunk starts before the last one ended`() {
        val text = (1..200).joinToString(" ") { "w$it" }
        val chunks = chunkText(text, maxChars = 200)
        val lastWord = chunks[0].split(" ").last()
        assertThat(chunks[1].split(" ").contains(lastWord)).isTrue()
    }

    // --- Bytes ---

    @Test
    fun `a vector survives the trip to bytes and back`() {
        val v = floatArrayOf(0.5f, -1.25f, 3e-7f, 0f)
        assertThat(v.toBytes().size).isEqualTo(16)
        assertThat(v.toBytes().toFloats().toList()).isEqualTo(v.toList())
    }

    // --- Words ---

    @Test
    fun `small words and short words are dropped`() {
        assertThat(queryWords("When is the dentist? Do I pay it?")).isEqualTo(setOf("dentist", "pay"))
    }

    @Test
    fun `Ukrainian small words are dropped and letters with marks stay`() {
        assertThat(queryWords("Коли мені треба оплатити рахунок за світло?"))
            .isEqualTo(setOf("оплатити", "рахунок", "світло"))
    }

    @Test
    fun `numbers count as words`() {
        assertThat(queryWords("bill for 1250 or 20")).isEqualTo(setOf("bill", "1250"))
    }

    // --- NoteIndex ---

    private val dentist = plainNote(1, "Dentist", "Dentist at 5 on Friday")
    private val milk = plainNote(2, "Groceries", "Buy milk and eggs")
    private val notes = FakeMeaningNoteStore(listOf(dentist, milk))
    private val chunks = FakeChunkStore()

    private fun index(embedder: FakeTextEmbedder, size: Int = DEFAULT_CHUNK_SIZE) =
        NoteIndex(notes, chunks, embedder, { size }, UnconfinedTestDispatcher())

    @Test
    fun `catchUp indexes every note once`() = runTest {
        val embedder = FakeTextEmbedder()
        val index = index(embedder)
        assertThat(index.catchUp()).isEqualTo(IndexResult.Done(2))
        assertThat(chunks.indexedNotes().sorted()).containsExactly(1L, 2L)
        assertThat(index.catchUp()).isEqualTo(IndexResult.Done(0))
        assertThat(chunks.replaces).isEqualTo(2)
    }

    @Test
    fun `catchUp drops chunks from another model`() = runTest {
        chunks.chunks.value = listOf(chunk(1, "old", 1f, 0f, modelId = "old:9"))
        index(FakeTextEmbedder()).catchUp()
        assertThat(chunks.chunks.value.all { it.modelId == "fake:1" }).isTrue()
        assertThat(chunks.indexedNotes().sorted()).containsExactly(1L, 2L)
    }

    @Test
    fun `without the model nothing is indexed`() = runTest {
        val embedder = FakeTextEmbedder(available = false)
        assertThat(index(embedder).catchUp()).isEqualTo(IndexResult.NoModel)
        assertThat(index(embedder).rebuild()).isEqualTo(IndexResult.NoModel)
        assertThat(embedder.calls).isEqualTo(0)
    }

    @Test
    fun `add replaces the old chunks and uses the chunk size`() = runTest {
        val long = plainNote(3, "Long", (1..300).joinToString(" ") { "w$it" })
        val index = index(FakeTextEmbedder(), size = 200)
        index.add(long)
        val first = chunks.chunks.value.size
        index.add(long)
        assertThat(chunks.chunks.value.size).isEqualTo(first)
        assertThat(first > 1).isTrue()
    }

    @Test
    fun `rebuild throws the index away and builds it again`() = runTest {
        chunks.chunks.value = listOf(chunk(9, "gone", 1f, 0f))
        assertThat(index(FakeTextEmbedder()).rebuild()).isEqualTo(IndexResult.Done(2))
        assertThat(chunks.indexedNotes().sorted()).containsExactly(1L, 2L)
    }

    @Test
    fun `the index is built inside one batch, so closing waits`() = runTest {
        var inside = 0
        val embedder = object : TextEmbedder by FakeTextEmbedder() {
            override suspend fun <T> using(block: suspend () -> T): T { inside++; return block() }
        }
        NoteIndex(notes, chunks, embedder, { 600 }, UnconfinedTestDispatcher()).catchUp()
        assertThat(inside > 0).isTrue()
    }

    private val searchIndex = NoteIndex(notes, chunks, FakeTextEmbedder(mapOf("doctor visit" to floatArrayOf(1f, 0f, 0f))), { 600 }, UnconfinedTestDispatcher())

    private fun fill() {
        chunks.chunks.value = listOf(
            chunk(1, "Dentist at 5 on Friday", 0.9f, 0.1f, 0f),
            chunk(2, "Buy milk and eggs, doctor said", 0f, 1f, 0f),
            chunk(3, "Doctor visit, the doctor called", 0.5f, 0.5f, 0f),
        )
    }

    @Test
    fun `byMeaning sorts by cosine`() = runTest {
        fill()
        assertThat(searchIndex.byMeaning("doctor visit").map { it.noteId }).containsExactly(1L, 3L, 2L)
    }

    @Test
    fun `byWords keeps only chunks with a word`() = runTest {
        fill()
        assertThat(searchIndex.byWords("doctor").map { it.noteId }).containsExactly(2L, 3L)
        assertThat(searchIndex.byWords("the")).isEmpty()
    }

    @Test
    fun `both lists together put the chunk on both lists first`() = runTest {
        fill()
        // Meaning: 1, 3, 2. Words: 3 (doctor, visit), 2 (doctor). Note 3 is high on both.
        assertThat(searchIndex.search("doctor visit").first().noteId).isEqualTo(3L)
        assertThat(searchIndex.find("doctor visit", SearchMode.WORDS).map { it.noteId }).containsExactly(3L, 2L)
        assertThat(searchIndex.find("doctor visit", SearchMode.MEANING).first().noteId).isEqualTo(1L)
    }

    @Test
    fun `fuse counts places, not scores`() {
        val a = Hit(1, "a", 0.99f, 0)
        val b = Hit(2, "b", 0.50f, 3)
        val c = Hit(3, "c", 0.60f, 1)
        val d = Hit(4, "d", 0.55f, 0)
        // c is second on both lists; a is first only by meaning, b first by words but fourth by meaning.
        assertThat(fuse(listOf(a, b, c, d)).first()).isEqualTo(c)
        assertThat(fuse(listOf(a, b, c, d), k = 2).size).isEqualTo(2)
    }

    @Test
    fun `bestPerNote keeps the first chunk of each note`() {
        val hits = listOf(Hit(1, "best", 0.9f, 0), Hit(2, "x", 0.8f, 0), Hit(1, "worse", 0.7f, 0))
        assertThat(bestPerNote(hits).map { it.text }).containsExactly("best", "x")
    }

    // --- Recall ---

    private val probes = listOf(SearchProbe(1, "q1", 1), SearchProbe(2, "q2", 2), SearchProbe(3, "q3", 3), SearchProbe(4, "q4", 4))
    private fun answers(vararg ids: Long): suspend (String) -> List<Hit> = { ids.map { Hit(it, "", 0f, 0) } }

    @Test
    fun `recallAt5 counts questions with the right note in the top 5`() = runTest {
        assertThat(recallAt5(probes, answers(1, 2, 9, 9, 9, 3))).isEqualTo(0.5f)
        assertThat(recallAt5(probes, answers(1, 2, 3, 4))).isEqualTo(1f)
        assertThat(recallAt5(probes, answers())).isEqualTo(0f)
        assertThat(recallAt5(emptyList(), answers(1))).isEqualTo(0f)
    }

    @Test
    fun `runProbes keeps the failures and the time per search`() = runTest {
        var t = 0L
        val run = runProbes(probes, SearchMode.BOTH, { t.also { t += 10 } }, answers(1, 2))
        assertThat(run.recall).isEqualTo(0.5f)
        assertThat(run.found).isEqualTo(2)
        assertThat(run.failed.map { it.probe.id }).containsExactly(3L, 4L)
        assertThat(run.results[2].top).containsExactly(1L, 2L)
        assertThat(run.msPerSearch).isEqualTo(10L)
    }

    @Test
    fun `runProbes on no questions is zero, not NaN`() = runTest {
        val run = runProbes(emptyList(), SearchMode.WORDS, { 0L }, answers(1))
        assertThat(run.recall).isEqualTo(0f)
        assertThat(run.msPerSearch).isEqualTo(0L)
        assertThat(run.results).isEmpty()
        assertThat(run).isInstanceOf(SearchRun::class)
    }
}

package com.isem.thirtyonedaysofandroidai.domain

import assertk.assertFailure
import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.hasSize
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isInstanceOf
import assertk.assertions.isNotNull
import assertk.assertions.isNull
import assertk.assertions.isTrue
import assertk.assertions.prop
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test

class AskTest {

    private val dentist = plainNote(1, "Dentist", "Dentist at 5 on Friday").copy(date = "2026-12-18")
    private val groceries = plainNote(2, "Groceries", "Buy milk and eggs")
    private val notes = FakeMeaningNoteStore(listOf(dentist, groceries))
    private val chunks = FakeChunkStore().apply {
        chunks.value = listOf(
            chunk(1, "Dentist\nDentist at 5 on Friday", 1f, 0f, 0f),
            chunk(2, "Groceries\nBuy milk and eggs", 0f, 1f, 0f),
        )
    }
    private val embedder = FakeTextEmbedder(mapOf("when is the doctor" to floatArrayOf(1f, 0f, 0f)))
    private val connectivity = FakeConnectivity()
    private val model = FakeNotesModel()

    private fun index(dispatcher: TestDispatcher) = NoteIndex(notes, chunks, embedder, { 600 }, dispatcher)

    private fun source(number: Int, note: Note, text: String = note.text) = Source(number, note, text)

    // --- plain and passes ---

    @Test
    fun `plain drops capitals and punctuation`() {
        assertThat("Rs. 1,840".plain()).isEqualTo("rs 1 840")
        assertThat("  Борщ: буряк, капуста!  ".plain()).isEqualTo("борщ буряк капуста")
    }

    @Test
    fun `a chunk passes on meaning or on two words`() {
        assertThat(passes(Hit(1, "", cosine = 0.82f, words = 0), limit = 0.82f)).isTrue()
        assertThat(passes(Hit(1, "", cosine = 0.10f, words = 2), limit = 0.82f)).isTrue()
        assertThat(passes(Hit(1, "", cosine = 0.81f, words = 1), limit = 0.82f)).isFalse()
    }

    @Test
    fun `Ask's own limit keeps the Pixel's answering notes and drops the unrelated ones`() {
        // Scores from the Day 18 run: the gas bill 0.74 and the gym 0.78 were lost at 0.82.
        listOf(0.72f, 0.74f, 0.78f).forEach { assertThat(passes(Hit(1, "", it, words = 1), MIN_SCORE)).isTrue() }
        listOf(0.53f, 0.65f).forEach { assertThat(passes(Hit(1, "", it, words = 1), MIN_SCORE)).isFalse() }
    }

    // --- gather ---

    @Test
    fun `gather keeps the close chunk and numbers it from 1`() = runTest {
        val sources = gather("when is the doctor", index(StandardTestDispatcher(testScheduler)), notes, limit = 0.82f)
        assertThat(sources).containsExactly(source(1, dentist, "Dentist\nDentist at 5 on Friday"))
    }

    @Test
    fun `gather lets a far chunk through when it shares two words`() = runTest {
        var seen = emptyList<Hit>()
        val sources = gather("buy eggs", index(StandardTestDispatcher(testScheduler)), notes, limit = 0.82f) { seen = it }
        assertThat(sources.map { it.note.id }).containsExactly(2L)
        assertThat(seen).hasSize(2) // the dropped dentist chunk is still in the log's list
    }

    @Test
    fun `gather finds nothing when no chunk is close`() = runTest {
        assertThat(gather("passport", index(StandardTestDispatcher(testScheduler)), notes, limit = 0.82f)).isEmpty()
    }

    // --- the prompt ---

    @Test
    fun `the prompt puts the sources first and the question last`() {
        val prompt = buildPrompt("When?", listOf(source(1, dentist, "Dentist at 5"), source(2, groceries)))
        assertThat(prompt).isEqualTo(
            """
            SOURCES
            [1] Dentist (2026-12-18)
            Dentist at 5

            [2] Groceries (no date)
            Buy milk and eggs

            QUESTION
            When?
            """.trimIndent()
        )
    }

    // --- checkAnswer ---

    private val sources = listOf(source(1, dentist), source(2, groceries))

    @Test
    fun `a quote with other capitals and punctuation still checks out`() {
        val answer = checkAnswer(RawAnswer(true, "Friday at 5.", listOf(RawCitation(1, "dentist AT 5, on friday"))), sources)
        assertThat(answer).isEqualTo(
            NotesAnswer.Grounded("Friday at 5.", listOf(Citation(sources[0], "dentist AT 5, on friday")))
        )
    }

    @Test
    fun `a quote may come from the title or the date`() {
        val answer = checkAnswer(
            RawAnswer(true, "On 18 December.", listOf(RawCitation(1, "2026-12-18"), RawCitation(2, "Groceries"))),
            sources,
        )
        assertThat(answer).isInstanceOf<NotesAnswer.Grounded>().prop(NotesAnswer.Grounded::citations).hasSize(2)
    }

    @Test
    fun `an invented quote and an unknown source are dropped`() {
        val answer = checkAnswer(
            RawAnswer(true, "Friday.", listOf(RawCitation(1, "at 6 on Friday"), RawCitation(7, "Dentist"), RawCitation(1, "on Friday"))),
            sources,
        )
        assertThat(answer).isEqualTo(NotesAnswer.Grounded("Friday.", listOf(Citation(sources[0], "on Friday"))))
    }

    @Test
    fun `an answer with no quote that checks out is not in the notes`() {
        val answer = checkAnswer(RawAnswer(true, "Paris.", listOf(RawCitation(1, "Paris is the capital"))), sources)
        assertThat(answer).isEqualTo(NotesAnswer.NotInNotes(NotFound.NO_CHECKED_SOURCE))
    }

    @Test
    fun `a note without a date never matches the word null`() {
        val answer = checkAnswer(RawAnswer(true, "null", listOf(RawCitation(2, "null"))), sources)
        assertThat(answer).isEqualTo(NotesAnswer.NotInNotes(NotFound.NO_CHECKED_SOURCE))
    }

    @Test
    fun `the model's own not found and a broken reply say why`() {
        assertThat(checkAnswer(RawAnswer(false, "", emptyList()), sources)).isEqualTo(NotesAnswer.NotInNotes(NotFound.NOT_IN_SOURCES))
        assertThat(checkAnswer(null, sources)).isEqualTo(NotesAnswer.NotInNotes(NotFound.NO_CHECKED_SOURCE))
    }

    @Test
    fun `an empty quote checks nothing`() {
        val answer = checkAnswer(RawAnswer(true, "Yes.", listOf(RawCitation(1, " ... "))), sources)
        assertThat(answer).isEqualTo(NotesAnswer.NotInNotes(NotFound.NO_CHECKED_SOURCE))
    }

    // --- NotesAsker ---

    private fun asker(dispatcher: TestDispatcher, log: (String) -> Unit = {}) =
        NotesAsker(index(dispatcher), notes, model, connectivity, log)

    @Test
    fun `no close note costs nothing, even offline`() = runTest {
        connectivity.online = false
        val stages = mutableListOf<AskStage>()
        val answer = asker(StandardTestDispatcher(testScheduler)).ask("passport", onStage = { stages += it })
        assertThat(answer).isEqualTo(NotesAnswer.NotInNotes(NotFound.NO_CLOSE_NOTE))
        assertThat(stages).containsExactly(AskStage.Searching)
        assertThat(model.prompts).isEmpty()
    }

    @Test
    fun `a grounded answer reports searching, then reading`() = runTest {
        model.reply = RawAnswer(true, "Friday at 5.", listOf(RawCitation(1, "at 5 on Friday")))
        val stages = mutableListOf<AskStage>()
        val answer = asker(StandardTestDispatcher(testScheduler)).ask("when is the doctor", onStage = { stages += it })
        assertThat(answer).isInstanceOf<NotesAnswer.Grounded>()
        assertThat(stages).hasSize(2)
        assertThat(stages[0]).isEqualTo(AskStage.Searching)
        assertThat(stages[1]).isInstanceOf<AskStage.Reading>().prop(AskStage.Reading::notes).isEqualTo(1)
        assertThat(model.prompts.single().endsWith("QUESTION\nwhen is the doctor")).isTrue()
    }

    @Test
    fun `offline with sources fails before the request`() = runTest {
        connectivity.online = false
        assertFailure { asker(StandardTestDispatcher(testScheduler)).ask("when is the doctor") }
            .isInstanceOf<AiException>().prop(AiException::error).isEqualTo(AiError.OFFLINE)
        assertThat(model.prompts).isEmpty()
    }

    @Test
    fun `a busy server is tried again`() = runTest {
        model.failures += AiException(AiError.SERVER_BUSY)
        model.reply = RawAnswer(true, "Friday.", listOf(RawCitation(1, "Friday")))
        val retries = mutableListOf<AiError>()
        val answer = asker(StandardTestDispatcher(testScheduler)).ask("when is the doctor", onRetry = { retries += it })
        assertThat(answer).isInstanceOf<NotesAnswer.Grounded>()
        assertThat(retries).containsExactly(AiError.SERVER_BUSY)
        assertThat(model.prompts).hasSize(2)
    }

    @Test
    fun `the log has scores but no text unless asked`() = runTest {
        model.reply = RawAnswer(true, "Friday.", listOf(RawCitation(1, "Friday")))
        val lines = mutableListOf<String>()
        asker(StandardTestDispatcher(testScheduler), log = { lines += it }).ask("when is the doctor")
        assertThat(lines.first()).isEqualTo("Ask: limit 0.68, hits [#1 1.00/0w sent, #2 0.00/0w dropped]")
        assertThat(lines.last()).isEqualTo("Ask: sent 1 chunks, found=true, citations 1 -> grounded, 1 checked")
        assertThat(lines.any { "doctor" in it || "Friday" in it }).isFalse()
    }

    // --- findQuote ---

    @Test
    fun `the quote is found in the note's own characters`() {
        val text = "Energy Co.\nAmount due 84.20 EUR"
        val range = findQuote(text, "amount due 84 20")
        assertThat(range?.let { text.substring(it) }).isEqualTo("Amount due 84.20")
    }

    @Test
    fun `a quote across a line break and in Ukrainian is found`() {
        val text = "Борщ\nБуряк, капуста — і сметана."
        assertThat(findQuote(text, "борщ буряк")?.let { text.substring(it) }).isEqualTo("Борщ\nБуряк")
        assertThat(findQuote(text, "і сметана")?.let { text.substring(it) }).isEqualTo("і сметана")
    }

    @Test
    fun `a quote that isn't there gives null`() {
        assertThat(findQuote("Buy milk", "buy bread")).isNull()
        assertThat(findQuote("Buy milk", "!!")).isNull()
    }

    // --- findQuoteAcross ---

    private fun List<IntRange?>.pieces(parts: List<String>) = mapIndexed { i, r -> r?.let { parts[i].substring(it) } }

    @Test
    fun `a quote inside one field is marked only there`() {
        val parts = listOf("Plant care", "Water the monstera every 7 days.", "")
        assertThat(findQuoteAcross(parts, "every 7 days").pieces(parts)).containsExactly(null, "every 7 days", null)
    }

    @Test
    fun `a quote from the title into the text is split between them`() {
        val parts = listOf("Plant care", "Water the monstera every 7 days.", "• Buy fertiliser")
        assertThat(findQuoteAcross(parts, "Plant care: water the monstera").pieces(parts))
            .containsExactly("Plant care", "Water the monstera", null)
    }

    @Test
    fun `a quote from the text into the to-dos is split between them`() {
        val parts = listOf("Dentist appointment", "Bring the X-ray.", "• Confirm by phone")
        assertThat(findQuoteAcross(parts, "Bring the X-ray. Confirm by phone").pieces(parts))
            .containsExactly(null, "Bring the X-ray", "Confirm by phone")
    }

    @Test
    fun `a quote that passes the check through the title is now marked too`() {
        // quoteIn joins title and chunk, so this citation survives the check.
        val note = plainNote(10, "Plant care", "Water the monstera every 7 days.")
        assertThat(quoteIn("Plant care Water the monstera", Source(1, note, note.text))).isTrue()
        assertThat(findQuoteAcross(listOf(note.title, note.text, ""), "Plant care Water the monstera").all { it == null }).isFalse()
    }

    @Test
    fun `a quote that is in no field marks nothing`() {
        val parts = listOf("Plant care", "Water the monstera", "")
        assertThat(findQuoteAcross(parts, "feed the cat")).containsExactly(null, null, null)
    }

    // --- quoteMarks: the same order as the check ---

    private val bill = Note(
        id = 20, kind = NoteKind.BILL, title = "Electricity bill", text = "Energy Co.\nAmount due 84.20 EUR",
        date = "2026-12-28", amount = 84.2, todos = "Pay the bill", photoPath = null,
    )
    private val billTodos = "• Pay the bill"

    private fun marks(quote: String) = quoteMarks(bill.title, bill.date, bill.text, billTodos, quote)

    @Test
    fun `a quote from the title into the date, as the prompt shows a source, is marked in both`() {
        val quote = "Electricity bill (2026-12-28)"
        assertThat(quoteIn(quote, Source(1, bill, "${bill.title}\n${bill.text}"))).isTrue()
        val m = marks(quote)
        assertThat(m.title?.let { bill.title.substring(it) }).isEqualTo("Electricity bill")
        assertThat(m.date?.let { bill.date!!.substring(it) }).isEqualTo("2026-12-28")
        assertThat(m.text).isNull()
    }

    @Test
    fun `a quote from the date into the chunk marks the date, the title and the text`() {
        val m = marks("2026-12-28 Electricity bill Energy Co")
        assertThat(m.date).isNotNull()
        assertThat(m.title?.let { bill.title.substring(it) }).isEqualTo("Electricity bill")
        assertThat(m.text?.let { bill.text.substring(it) }).isEqualTo("Energy Co")
    }

    @Test
    fun `a quote only in the date marks only the date`() {
        assertThat(marks("2026-12-28")).isEqualTo(QuoteMarks(date = 0..9))
    }

    @Test
    fun `a note without a date still marks a title-to-text quote`() {
        val m = quoteMarks("Plant care", null, "Water the monstera", "", "Plant care. Water the monstera")
        assertThat(m).isEqualTo(QuoteMarks(title = 0..9, text = 0..17))
    }
}

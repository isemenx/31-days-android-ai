package com.isem.thirtyonedaysofandroidai.domain

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.nio.ByteBuffer
import java.nio.ByteOrder

// Search by meaning: every note is cut into chunks, each chunk is embedded once and stored, and a
// question finds the closest chunks by meaning, by words, or both merged by their places.

// --- Chunks ---

/** The course's default, and the two sizes the final check compares it with. */
const val DEFAULT_CHUNK_SIZE = 600
val CHUNK_SIZES = listOf(200, DEFAULT_CHUNK_SIZE, 1500)

/**
 * The course's chunkText: cut at a paragraph, a line, a sentence or a word, whichever comes first on
 * that list, and start each new chunk a little before the last one ended. Short notes stay one chunk.
 */
fun chunkText(text: String, maxChars: Int = DEFAULT_CHUNK_SIZE, overlap: Int = 100): List<String> {
    val clean = text.trim()
    val chunks = mutableListOf<String>()
    var start = 0
    while (start < clean.length) {
        var end = minOf(start + maxChars, clean.length)
        if (end < clean.length) {
            val window = clean.substring(start, end)
            val cut = listOf("\n\n", "\n", ". ", " ")
                .map { window.lastIndexOf(it) }
                .firstOrNull { it > maxChars / 2 }
            if (cut != null) end = start + cut + 1
        }
        chunks += clean.substring(start, end).trim()
        if (end == clean.length) break
        val back = clean.indexOf(' ', end - overlap) // start the overlap on a whole word
        start = if (back in 0 until end - 1) back + 1 else end
    }
    return chunks.filter { it.isNotEmpty() }
}

/** Room can't keep a FloatArray: 4 bytes a number, 3 KB a vector. */
fun FloatArray.toBytes(): ByteArray =
    ByteBuffer.allocate(size * 4).order(ByteOrder.LITTLE_ENDIAN)
        .also { it.asFloatBuffer().put(this) }.array()

fun ByteArray.toFloats(): FloatArray =
    FloatArray(size / 4).also {
        ByteBuffer.wrap(this).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer().get(it)
    }

/** One chunk of a note with its vector, and the model that made it. */
class StoredChunk(val noteId: Long, val text: String, val vector: FloatArray, val modelId: String)

/** The index: its own database file, a copy that can always be rebuilt from the notes. */
interface ChunkStore {
    /** Drops the note's old chunks and keeps [chunks], in one transaction. */
    suspend fun replace(noteId: Long, chunks: List<StoredChunk>)
    suspend fun deleteOtherModels(modelId: String)
    suspend fun indexedNotes(): List<Long>
    suspend fun all(): List<StoredChunk>
    suspend fun clear()
    fun count(): Flow<Int>
}

/** The chunk size the index is built with; the test screen changes it and rebuilds. */
interface ChunkSizeStore {
    val size: Flow<Int>
    suspend fun set(size: Int)
}

// --- Words ---

/**
 * Words in almost every question; they say nothing about which note fits. The course's English list,
 * plus the Ukrainian ones a question in Ukrainian is full of (two-letter words are dropped anyway).
 */
val SMALL_WORDS = (
    "the and for are was what when where which who how does did can you your " +
        "have has this that with from about there " +
        "що коли який яка яке які мені мене треба для про від мій моя моє мої цей ця там тут вже ще або щоб"
    ).split(" ").toSet()

/** The question's words, lower case, split the course's way (it works for Hindi and Ukrainian). */
fun queryWords(query: String): Set<String> =
    query.lowercase().split(Regex("[^\\p{L}\\p{M}\\p{N}]+"))
        .filter { it.length > 2 && it !in SMALL_WORDS }
        .toSet()

// --- Search ---

enum class SearchMode { WORDS, MEANING, BOTH }

/** A chunk that matched: [cosine] for meaning, [words] for how many of the question's words it has. */
data class Hit(val noteId: Long, val text: String, val cosine: Float, val words: Int)

/** What [NoteIndex.catchUp] did. */
sealed interface IndexResult {
    data object NoModel : IndexResult
    data class Done(val added: Int) : IndexResult
}

/**
 * The course's NoteIndex. The question uses forQuery and the notes forDocument. [chunkSize] is read
 * for every note, so a rebuild after a change uses the new size.
 */
class NoteIndex(
    private val notes: NoteStore,
    private val chunks: ChunkStore,
    private val embedder: TextEmbedder,
    private val chunkSize: suspend () -> Int = { DEFAULT_CHUNK_SIZE },
    private val background: CoroutineDispatcher = Dispatchers.Default,
) {
    private val lock = Mutex() // one catch-up or rebuild at a time

    /** Replaces the note's old chunks, so editing a note never leaves old text behind. */
    suspend fun add(note: Note) {
        val size = chunkSize()
        val rows = embedder.using {
            chunkText("${note.title}\n${note.text}\n${note.todos}", size).map { piece ->
                StoredChunk(note.id, piece, embedder.forDocument(note.title, piece), embedder.modelId)
            }
        }
        chunks.replace(note.id, rows)
    }

    /** Indexes every note that isn't indexed yet. Safe to run again and again. */
    suspend fun catchUp(): IndexResult = lock.withLock { catchUpLocked() }

    /** Throws the index away and builds it again, with the current chunk size. */
    suspend fun rebuild(): IndexResult = lock.withLock {
        if (!embedder.isAvailable) return IndexResult.NoModel
        chunks.clear()
        catchUpLocked()
    }

    private suspend fun catchUpLocked(): IndexResult {
        if (!embedder.isAvailable) return IndexResult.NoModel
        chunks.deleteOtherModels(embedder.modelId) // a new model means new vectors
        val done = chunks.indexedNotes().toSet()
        val todo = notes.all().first().filter { it.id !in done }
        embedder.using { todo.forEach { add(it) } }
        return IndexResult.Done(todo.size)
    }

    /** One pass scores every chunk both ways. */
    private suspend fun score(query: String): List<Hit> {
        val q = embedder.forQuery(query)
        val words = queryWords(query)
        val all = chunks.all()
        return withContext(background) {
            all.map { c ->
                val text = c.text.lowercase()
                Hit(c.noteId, c.text, dot(q, c.vector), words.count { it in text })
            }
        }
    }

    suspend fun byMeaning(query: String, k: Int = 5) = score(query).sortedByDescending { it.cosine }.take(k)

    suspend fun byWords(query: String, k: Int = 5) =
        score(query).filter { it.words > 0 }.sortedByDescending { it.words }.take(k)

    suspend fun search(query: String, k: Int = 5): List<Hit> = fuse(score(query), k)

    suspend fun find(query: String, mode: SearchMode, k: Int = 5): List<Hit> = when (mode) {
        SearchMode.WORDS -> byWords(query, k)
        SearchMode.MEANING -> byMeaning(query, k)
        SearchMode.BOTH -> search(query, k)
    }
}

/**
 * Reciprocal rank fusion: a cosine and a word count are on different scales, so only the places count.
 * A high place on either list counts, on both lists counts more; the 60 stops first place winning all.
 */
fun fuse(hits: List<Hit>, k: Int = 5): List<Hit> {
    val meaning = hits.sortedByDescending { it.cosine }.take(20)
    val words = hits.filter { it.words > 0 }.sortedByDescending { it.words }.take(20)
    val points = HashMap<Hit, Double>()
    for (list in listOf(meaning, words)) {
        list.forEachIndexed { place, hit -> points.merge(hit, 1.0 / (60 + place + 1), Double::plus) }
    }
    return points.entries.sortedByDescending { it.value }.take(k).map { it.key }
}

/** A note that matches with several chunks shows only its best one: the first in the list. */
fun bestPerNote(hits: List<Hit>): List<Hit> = hits.distinctBy { it.noteId }

// --- Giving the search a score ---

/** A test question and the note that answers it. */
data class SearchProbe(val id: Long = 0, val question: String, val noteId: Long)

interface ProbeStore {
    /** Oldest first. */
    fun all(): Flow<List<SearchProbe>>
    suspend fun add(question: String, noteId: Long): Long
    suspend fun delete(id: Long)
}

/** The course's recallAt5: how many questions had the right note in the top 5? */
suspend fun recallAt5(probes: List<SearchProbe>, search: suspend (String) -> List<Hit>): Float {
    if (probes.isEmpty()) return 0f
    val found = probes.count { p -> search(p.question).take(5).any { it.noteId == p.noteId } }
    return found.toFloat() / probes.size
}

/** One question in a run: the top 5 notes it got, and whether the right one was there. */
data class ProbeResult(val probe: SearchProbe, val top: List<Long>, val found: Boolean)

/** One search mode over every question: Recall@5 and how long one search took. */
data class SearchRun(val mode: SearchMode, val recall: Float, val msPerSearch: Long, val results: List<ProbeResult>) {
    val found get() = results.count { it.found }
    val failed get() = results.filterNot { it.found }
}

/** Like [recallAt5], but keeps each question's top 5 and the time, for the test screen. */
suspend fun runProbes(
    probes: List<SearchProbe>,
    mode: SearchMode,
    now: () -> Long,
    search: suspend (String) -> List<Hit>,
): SearchRun {
    var total = 0L
    val results = probes.map { p ->
        val start = now()
        val top = search(p.question).take(5).map { it.noteId }
        total += now() - start
        ProbeResult(p, top, p.noteId in top)
    }
    val recall = if (probes.isEmpty()) 0f else results.count { it.found }.toFloat() / probes.size
    return SearchRun(mode, recall, if (probes.isEmpty()) 0 else total / probes.size, results)
}

/** Schedules the index work in the background, so it runs even when the app is closed. */
interface IndexScheduler {
    /** Catches up, or with [rebuild] throws the index away and builds it again. */
    fun indexSoon(rebuild: Boolean = false)
    val isIndexing: Flow<Boolean>
}

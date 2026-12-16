package com.isem.thirtyonedaysofandroidai.domain

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

/**
 * Vectors by text: [vectors] for the texts a test cares about, a fixed one for the rest. Each vector
 * is normalised, like the real embedder's. [gate] holds every call until it completes.
 */
class FakeTextEmbedder(
    private val vectors: Map<String, FloatArray> = emptyMap(),
    var available: Boolean = true,
    var error: Exception? = null,
    var gate: CompletableDeferred<Unit>? = null,
) : TextEmbedder {
    var calls = 0
    var closed = 0
    private var loaded = false

    override val modelId = "fake:1"
    override val isAvailable get() = available
    override val isLoaded get() = loaded

    override suspend fun forSimilarity(text: String) = embed(text)
    override suspend fun forQuery(text: String) = embed(text)
    override suspend fun forDocument(title: String, text: String) = embed("$title. $text")

    private suspend fun embed(text: String): FloatArray {
        calls++
        gate?.await()
        error?.let { throw it }
        loaded = true
        return normalize(vectors[text] ?: floatArrayOf(0f, 0f, 1f))
    }

    override suspend fun close() {
        closed++
        loaded = false
    }
}

class FakePairStore : PairStore {
    val pairs = MutableStateFlow<List<ScoredPair>>(emptyList())
    private var nextId = 1L

    override fun all(): Flow<List<ScoredPair>> = pairs.map { list -> list.sortedByDescending { it.score } }
    override suspend fun add(pair: ScoredPair): Long {
        val id = nextId++
        pairs.value = pairs.value + pair.copy(id = id)
        return id
    }
    override suspend fun setSame(id: Long, same: Boolean) {
        pairs.value = pairs.value.map { if (it.id == id) it.copy(same = same) else it }
    }
    override suspend fun setScore(id: Long, score: Float) {
        pairs.value = pairs.value.map { if (it.id == id) it.copy(score = score) else it }
    }
    override suspend fun clear() {
        pairs.value = emptyList()
    }
}

class FakeLimitStore(start: Float = DEFAULT_LIMIT) : LimitStore {
    override val limit = MutableStateFlow(start)
    override suspend fun set(limit: Float) {
        this.limit.value = limit
    }
}

class FakeMeaningNoteStore(notes: List<Note> = emptyList()) : NoteStore {
    val notes = MutableStateFlow(notes)
    override fun all(): Flow<List<Note>> = notes
    override suspend fun insert(note: Note): Long = error("Not used")
    override suspend fun byId(id: Long): Note? = notes.value.firstOrNull { it.id == id }
}

fun plainNote(id: Long, title: String, text: String = "") =
    Note(id = id, kind = NoteKind.OTHER, title = title, text = text, date = null, amount = null, todos = "", photoPath = null)

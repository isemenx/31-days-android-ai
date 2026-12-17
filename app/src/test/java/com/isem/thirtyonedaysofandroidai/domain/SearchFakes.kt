package com.isem.thirtyonedaysofandroidai.domain

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

class FakeChunkStore : ChunkStore {
    val chunks = MutableStateFlow<List<StoredChunk>>(emptyList())
    var replaces = 0

    override suspend fun replace(noteId: Long, chunks: List<StoredChunk>) {
        replaces++
        this.chunks.value = this.chunks.value.filter { it.noteId != noteId } + chunks
    }
    override suspend fun deleteOtherModels(modelId: String) {
        chunks.value = chunks.value.filter { it.modelId == modelId }
    }
    override suspend fun indexedNotes() = chunks.value.map { it.noteId }.distinct()
    override suspend fun all() = chunks.value
    override suspend fun clear() {
        chunks.value = emptyList()
    }
    override fun count(): Flow<Int> = chunks.map { it.size }
}

class FakeChunkSizeStore(start: Int = DEFAULT_CHUNK_SIZE) : ChunkSizeStore {
    override val size = MutableStateFlow(start)
    override suspend fun set(size: Int) {
        this.size.value = size
    }
}

class FakeProbeStore(probes: List<SearchProbe> = emptyList()) : ProbeStore {
    val probes = MutableStateFlow(probes)
    private var nextId = (probes.maxOfOrNull { it.id } ?: 0) + 1

    override fun all(): Flow<List<SearchProbe>> = probes
    override suspend fun add(question: String, noteId: Long): Long {
        val id = nextId++
        probes.value = probes.value + SearchProbe(id, question, noteId)
        return id
    }
    override suspend fun delete(id: Long) {
        probes.value = probes.value.filter { it.id != id }
    }
}

class FakeIndexScheduler : IndexScheduler {
    val runs = mutableListOf<Boolean>()
    override val isIndexing = MutableStateFlow(false)
    override fun indexSoon(rebuild: Boolean) {
        runs += rebuild
    }
}

fun chunk(noteId: Long, text: String, vararg vector: Float, modelId: String = "fake:1") =
    StoredChunk(noteId, text, normalize(vector), modelId)

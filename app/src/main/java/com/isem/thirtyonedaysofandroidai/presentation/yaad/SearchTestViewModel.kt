package com.isem.thirtyonedaysofandroidai.presentation.yaad

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.isem.thirtyonedaysofandroidai.domain.CHUNK_SIZES
import com.isem.thirtyonedaysofandroidai.domain.ChunkSizeStore
import com.isem.thirtyonedaysofandroidai.domain.ChunkStore
import com.isem.thirtyonedaysofandroidai.domain.DEFAULT_CHUNK_SIZE
import com.isem.thirtyonedaysofandroidai.domain.IndexScheduler
import com.isem.thirtyonedaysofandroidai.domain.Note
import com.isem.thirtyonedaysofandroidai.domain.NoteIndex
import com.isem.thirtyonedaysofandroidai.domain.NoteStore
import com.isem.thirtyonedaysofandroidai.domain.ProbeStore
import com.isem.thirtyonedaysofandroidai.domain.SearchMode
import com.isem.thirtyonedaysofandroidai.domain.SearchProbe
import com.isem.thirtyonedaysofandroidai.domain.SearchRun
import com.isem.thirtyonedaysofandroidai.domain.TextEmbedder
import com.isem.thirtyonedaysofandroidai.domain.runProbes
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Locale

data class SearchTestUiState(
    val probes: List<SearchProbe> = emptyList(),
    val notes: List<Note> = emptyList(),
    val question: String = "",
    val pickedNote: Long? = null,
    val chunkSize: Int = DEFAULT_CHUNK_SIZE,
    val chunks: Int = 0,
    val indexing: Boolean = false,
    val running: Boolean = false,
    /** Searches done of [probes] × 3 while Run works. */
    val done: Int = 0,
    /** Words, Meaning, Both: the last run, and the chunk size it ran on. */
    val runs: List<SearchRun> = emptyList(),
    val runChunkSize: Int? = null,
    val noModel: Boolean = false,
    val error: String? = null,
) {
    val canAdd: Boolean get() = question.isNotBlank() && pickedNote != null && notes.any { it.id == pickedNote }
    val canRun: Boolean get() = probes.isNotEmpty() && !running && !indexing && !noModel
    val total: Int get() = probes.size * SearchMode.entries.size
    fun title(noteId: Long): String? = notes.firstOrNull { it.id == noteId }?.title
}

/**
 * Test my search: the person's own questions, each with the note that answers it; Run gives
 * Recall@5 and the time of one search for Words, Meaning and Both, and lists what failed.
 */
class SearchTestViewModel(
    private val index: NoteIndex,
    private val notes: NoteStore,
    private val probes: ProbeStore,
    private val chunks: ChunkStore,
    private val chunkSizes: ChunkSizeStore,
    private val embedder: TextEmbedder,
    private val scheduler: IndexScheduler,
    private val now: () -> Long,
    private val log: (String) -> Unit = {},
    /** Questions reach the log only in debug builds. */
    private val logText: Boolean = true,
) : ViewModel() {

    private val _uiState = MutableStateFlow(SearchTestUiState(noModel = !embedder.isAvailable))
    val uiState: StateFlow<SearchTestUiState> = _uiState.asStateFlow()

    private var runJob: Job? = null

    init {
        viewModelScope.launch { probes.all().collect { list -> _uiState.update { it.copy(probes = list) } } }
        viewModelScope.launch { notes.all().collect { list -> _uiState.update { it.copy(notes = list) } } }
        viewModelScope.launch { chunks.count().collect { n -> _uiState.update { it.copy(chunks = n) } } }
        viewModelScope.launch { chunkSizes.size.collect { size -> _uiState.update { it.copy(chunkSize = size) } } }
        viewModelScope.launch { scheduler.isIndexing.collect { busy -> _uiState.update { it.copy(indexing = busy) } } }
    }

    fun onQuestion(text: String) = _uiState.update { it.copy(question = text) }

    fun pickNote(id: Long) = _uiState.update { it.copy(pickedNote = id) }

    fun add() {
        val state = _uiState.value
        if (!state.canAdd) return
        val question = state.question.trim()
        val noteId = state.pickedNote ?: return
        _uiState.update { it.copy(question = "", pickedNote = null) }
        viewModelScope.launch { probes.add(question, noteId) }
    }

    fun delete(id: Long) {
        viewModelScope.launch { probes.delete(id) }
    }

    /** A new size means new chunks: save it and rebuild the index in the background. */
    fun setChunkSize(size: Int) {
        if (size !in CHUNK_SIZES || size == _uiState.value.chunkSize || _uiState.value.running) return
        viewModelScope.launch {
            chunkSizes.set(size)
            scheduler.indexSoon(rebuild = true)
        }
    }

    fun rebuild() {
        if (_uiState.value.running || _uiState.value.noModel) return
        scheduler.indexSoon(rebuild = true)
    }

    fun checkModel() {
        val missing = !embedder.isAvailable
        _uiState.update { it.copy(noModel = missing) }
        if (!missing) scheduler.indexSoon()
    }

    /** Runs every question through Words, Meaning and Both. Ignored while running or indexing. */
    fun run() {
        val state = _uiState.value
        if (!state.canRun) return
        val list = state.probes
        val size = state.chunkSize
        _uiState.update { it.copy(running = true, done = 0, error = null) }
        runJob = viewModelScope.launch {
            try {
                val runs = embedder.using {
                    SearchMode.entries.map { mode ->
                        runProbes(list, mode, now) { question ->
                            index.find(question, mode).also { _uiState.update { s -> s.copy(done = s.done + 1) } }
                        }
                    }
                }
                runs.forEach { run -> log(line(run, size, list.size)) }
                if (logText) {
                    runs.forEach { run ->
                        run.failed.forEach { log("  ${run.mode.name.lowercase()} missed \"${it.probe.question}\" -> top ${it.top}") }
                    }
                }
                _uiState.update { it.copy(running = false, runs = runs, runChunkSize = size) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                log("Run failed: ${e.javaClass.simpleName}")
                _uiState.update { it.copy(running = false, error = e.message ?: e.javaClass.simpleName) }
            }
        }
    }

    private fun line(run: SearchRun, size: Int, questions: Int) = String.format(
        Locale.US, "%-8s Recall@5 %.1f (%d of %d), %d ms per search, chunk %d",
        run.mode.name.lowercase() + ":", run.recall, run.found, questions, run.msPerSearch, size,
    )
}

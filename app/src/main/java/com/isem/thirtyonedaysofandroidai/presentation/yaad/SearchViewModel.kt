package com.isem.thirtyonedaysofandroidai.presentation.yaad

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.isem.thirtyonedaysofandroidai.domain.Hit
import com.isem.thirtyonedaysofandroidai.domain.IndexScheduler
import com.isem.thirtyonedaysofandroidai.domain.Note
import com.isem.thirtyonedaysofandroidai.domain.NoteIndex
import com.isem.thirtyonedaysofandroidai.domain.NoteStore
import com.isem.thirtyonedaysofandroidai.domain.SearchMode
import com.isem.thirtyonedaysofandroidai.domain.TextEmbedder
import com.isem.thirtyonedaysofandroidai.domain.bestPerNote
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** A note that matched, with its best chunk. */
data class SearchResult(val note: Note, val hit: Hit)

data class SearchUiState(
    val query: String = "",
    val mode: SearchMode = SearchMode.BOTH,
    val results: List<SearchResult> = emptyList(),
    val searching: Boolean = false,
    /** A search for the query on screen has finished, so an empty list means nothing matched. */
    val searched: Boolean = false,
    val indexing: Boolean = false,
    val noModel: Boolean = false,
    val error: String? = null,
)

/** The text and the filter to search for. [now] skips the 300 ms wait (a chip, a finished index). */
private data class SearchRequest(val query: String, val mode: SearchMode, val now: Boolean, val seq: Int)

/**
 * Search: waits 300 ms after the last key, and a new search cancels the old one. Opening it
 * catches the index up, so notes saved before the index existed become searchable too.
 * [query] is what the field starts with (Ask's "Search instead"); it is searched at once.
 */
@OptIn(FlowPreview::class)
class SearchViewModel(
    private val index: NoteIndex,
    private val notes: NoteStore,
    private val embedder: TextEmbedder,
    private val scheduler: IndexScheduler,
    query: String = "",
    private val debounceMs: Long = 300,
    private val maxResults: Int = 10,
    private val log: (String) -> Unit = {},
) : ViewModel() {

    private val _uiState = MutableStateFlow(SearchUiState(query = query, noModel = !embedder.isAvailable))
    val uiState: StateFlow<SearchUiState> = _uiState.asStateFlow()

    private val requests = MutableStateFlow(SearchRequest(query, SearchMode.BOTH, now = true, seq = 0))

    init {
        if (embedder.isAvailable) scheduler.indexSoon()
        viewModelScope.launch {
            var was = false
            scheduler.isIndexing.collect { indexing ->
                _uiState.update { it.copy(indexing = indexing) }
                // A note saved a moment ago is in the index now: search again.
                if (was && !indexing) again()
                was = indexing
            }
        }
        viewModelScope.launch {
            requests.debounce { if (it.now) 0L else debounceMs }.collectLatest { search(it) }
        }
    }

    fun onQuery(query: String) {
        _uiState.update { it.copy(query = query, searched = false) }
        requests.update { SearchRequest(query, it.mode, now = false, seq = it.seq + 1) }
    }

    fun onMode(mode: SearchMode) {
        if (mode == _uiState.value.mode) return
        _uiState.update { it.copy(mode = mode, searched = false) }
        requests.update { SearchRequest(it.query, mode, now = true, seq = it.seq + 1) }
    }

    /** The model file may have arrived: index and search again. */
    fun checkModel() {
        val missing = !embedder.isAvailable
        _uiState.update { it.copy(noModel = missing) }
        if (!missing) {
            scheduler.indexSoon()
            again()
        }
    }

    fun retry() = again()

    private fun again() {
        requests.update { it.copy(now = true, seq = it.seq + 1) }
    }

    private suspend fun search(request: SearchRequest) {
        val query = request.query.trim()
        if (query.isEmpty() || _uiState.value.noModel) {
            _uiState.update { it.copy(results = emptyList(), searching = false, searched = false, error = null) }
            return
        }
        _uiState.update { it.copy(searching = true, error = null) }
        try {
            val hits = bestPerNote(index.find(query, request.mode, k = maxResults * 3)).take(maxResults)
            val results = hits.mapNotNull { hit -> notes.byId(hit.noteId)?.let { SearchResult(it, hit) } }
            log("Search ${request.mode.name.lowercase()}: ${results.size} notes")
            _uiState.update { it.copy(results = results, searching = false, searched = true) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log("Search failed: ${e.javaClass.simpleName}")
            _uiState.update { it.copy(searching = false, searched = false, error = e.message ?: e.javaClass.simpleName) }
        }
    }
}

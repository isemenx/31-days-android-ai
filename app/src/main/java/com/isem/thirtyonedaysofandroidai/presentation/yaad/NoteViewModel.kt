package com.isem.thirtyonedaysofandroidai.presentation.yaad

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.isem.thirtyonedaysofandroidai.domain.DEFAULT_LIMIT
import com.isem.thirtyonedaysofandroidai.domain.LimitStore
import com.isem.thirtyonedaysofandroidai.domain.Note
import com.isem.thirtyonedaysofandroidai.domain.NoteStore
import com.isem.thirtyonedaysofandroidai.domain.TextEmbedder
import com.isem.thirtyonedaysofandroidai.domain.similarNotes
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Locale

/** What the "Similar notes" section shows. */
sealed interface SimilarState {
    /** The model file isn't on the phone: the screen shows the adb command. */
    data object NoModel : SimilarState

    /** Working; [loadingModel] is the slow first load. */
    data class Working(val loadingModel: Boolean) : SimilarState

    /** Up to three notes at or above the limit; [hidden] of the three closest were under it. */
    data class Done(val notes: List<Pair<Note, Float>>, val hidden: Int) : SimilarState

    data class Failed(val reason: String) : SimilarState
}

data class NoteUiState(
    val note: Note? = null,
    /** The note was deleted or never existed. */
    val gone: Boolean = false,
    val similar: SimilarState = SimilarState.Working(loadingModel = false),
    /** The limit in use: [DEFAULT_LIMIT] until the Meaning lab changes it. */
    val limit: Float = DEFAULT_LIMIT,
)

/** Day 16, the note screen: the note and the three closest notes by meaning, on the phone. */
class NoteViewModel(
    private val noteId: Long,
    private val store: NoteStore,
    private val embedder: TextEmbedder,
    private val limits: LimitStore,
    private val log: (String) -> Unit = {},
) : ViewModel() {

    private val _uiState = MutableStateFlow(NoteUiState())
    val uiState: StateFlow<NoteUiState> = _uiState.asStateFlow()

    private var job: Job? = null

    init {
        refresh()
    }

    /** Finds the similar notes again: Check again after pushing the model, or Retry after an error. */
    fun refresh() {
        if (job?.isActive == true) return
        job = viewModelScope.launch {
            val note = _uiState.value.note ?: store.byId(noteId)
            if (note == null) {
                _uiState.update { it.copy(gone = true) }
                return@launch
            }
            _uiState.update { it.copy(note = note, limit = limits.limit.first()) }
            if (!embedder.isAvailable) {
                _uiState.update { it.copy(similar = SimilarState.NoModel) }
                return@launch
            }
            _uiState.update { it.copy(similar = SimilarState.Working(loadingModel = !embedder.isLoaded)) }
            try {
                val closest = similarNotes(note, store.all().first(), embedder)
                val limit = limits.limit.first()
                val (shown, hidden) = closest.partition { it.second >= limit }
                log(
                    "Similar to #${note.id}: " + closest.joinToString { (n, s) -> "#${n.id} ${"%.2f".format(Locale.US, s)}" }
                )
                _uiState.update { it.copy(similar = SimilarState.Done(shown, hidden.size), limit = limit) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(similar = SimilarState.Failed(e.reason())) }
            } catch (e: OutOfMemoryError) {
                _uiState.update { it.copy(similar = SimilarState.Failed(e.reason())) }
            }
        }
    }
}

internal fun Throwable.reason(): String = message?.takeIf { it.isNotBlank() } ?: javaClass.simpleName

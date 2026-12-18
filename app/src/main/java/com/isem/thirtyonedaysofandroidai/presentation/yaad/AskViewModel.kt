package com.isem.thirtyonedaysofandroidai.presentation.yaad

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.isem.thirtyonedaysofandroidai.domain.AiError
import com.isem.thirtyonedaysofandroidai.domain.AskStage
import com.isem.thirtyonedaysofandroidai.domain.IndexScheduler
import com.isem.thirtyonedaysofandroidai.domain.NotesAnswer
import com.isem.thirtyonedaysofandroidai.domain.NotesAsker
import com.isem.thirtyonedaysofandroidai.domain.TextEmbedder
import com.isem.thirtyonedaysofandroidai.domain.aiError
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** One question and its answer. [sent] is how many chunks of the notes went to Gemini: 0 hides the line. */
data class AskTurn(val id: Int, val question: String, val answer: NotesAnswer, val sent: Int)

/** What the screen is doing right now. */
sealed interface AskStatus {
    data object Idle : AskStatus

    /** [stage] is null until askNotes reports one; [retrying] while withRetry waits for the next try. */
    data class Working(val question: String, val stage: AskStage? = null, val retrying: AiError? = null) : AskStatus

    /** The question went back into the field; Try again sends it. */
    data class Failed(val error: AiError) : AskStatus
}

data class AskUiState(
    val draft: String = "",
    /** Earlier questions and answers, oldest first. */
    val turns: List<AskTurn> = emptyList(),
    val status: AskStatus = AskStatus.Idle,
    /** The EmbeddingGemma file isn't on the phone, so the notes can't be searched. */
    val noModel: Boolean = false,
) {
    val canSend: Boolean get() = draft.isNotBlank() && status !is AskStatus.Working && !noModel
}

/**
 * Day 18, Ask: a question goes through [NotesAsker] (search on the phone, then Gemini with the chunks that
 * passed), and the screen shows each stage as it happens. A failed request puts the question back.
 */
class AskViewModel(
    private val asker: NotesAsker,
    private val embedder: TextEmbedder,
    private val scheduler: IndexScheduler,
) : ViewModel() {

    private val _uiState = MutableStateFlow(AskUiState(noModel = !embedder.isAvailable))
    val uiState: StateFlow<AskUiState> = _uiState.asStateFlow()

    private var job: Job? = null
    private var nextId = 1

    init {
        // Notes saved before the index existed become searchable, as on the Search screen.
        if (embedder.isAvailable) scheduler.indexSoon()
    }

    fun onDraft(text: String) = _uiState.update { it.copy(draft = text) }

    /** An example chip: its question goes straight in. */
    fun askExample(question: String) {
        _uiState.update { it.copy(draft = question) }
        send()
    }

    fun retry() = send()

    fun send() {
        val state = _uiState.value
        if (!state.canSend || job?.isActive == true) return
        val question = state.draft.trim()
        _uiState.update { it.copy(draft = "", status = AskStatus.Working(question)) }
        job = viewModelScope.launch {
            var sent = 0
            try {
                val answer = asker.ask(
                    question,
                    onStage = { stage ->
                        if (stage is AskStage.Reading) sent = stage.sources.size
                        working { it.copy(stage = stage, retrying = null) }
                    },
                    onRetry = { error -> working { it.copy(retrying = error) } },
                )
                _uiState.update {
                    it.copy(turns = it.turns + AskTurn(nextId++, question, answer, sent), status = AskStatus.Idle)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Keep the question: back in the field, unless something new was typed meanwhile.
                _uiState.update {
                    it.copy(draft = it.draft.ifBlank { question }, status = AskStatus.Failed(e.aiError()))
                }
            }
        }
    }

    /** The model file may have arrived. */
    fun checkModel() {
        val missing = !embedder.isAvailable
        _uiState.update { it.copy(noModel = missing) }
        if (!missing) scheduler.indexSoon()
    }

    private fun working(change: (AskStatus.Working) -> AskStatus.Working) {
        _uiState.update { s -> (s.status as? AskStatus.Working)?.let { s.copy(status = change(it)) } ?: s }
    }
}

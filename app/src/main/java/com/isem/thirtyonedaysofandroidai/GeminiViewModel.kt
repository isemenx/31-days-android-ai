package com.isem.thirtyonedaysofandroidai

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.time.Duration
import kotlin.time.TimeSource

data class GeminiUiState(
    val isStreaming: Boolean = false,
    val reply: String? = null,
    val promptTokens: Int? = null,
    val ttft: Duration? = null,
    val total: Duration? = null,
    val cancelled: Boolean = false,
    val error: String? = null,
)

// All parameters have defaults, so the JVM also gets the no-arg constructor that viewModel() needs.
class GeminiViewModel(
    private val client: GeminiClient = FirebaseGeminiClient(MODEL_NAME),
    private val timeSource: TimeSource = TimeSource.Monotonic,
) : ViewModel() {

    private val _uiState = MutableStateFlow(GeminiUiState())
    val uiState: StateFlow<GeminiUiState> = _uiState.asStateFlow()

    private var streamJob: Job? = null

    fun send(prompt: String) {
        if (prompt.isBlank() || _uiState.value.isStreaming) return

        _uiState.value = GeminiUiState(isStreaming = true)
        streamJob = viewModelScope.launch {
            try {
                // Separate request, so it runs before the timer and does not inflate TTFT.
                val tokens = client.countTokens(prompt)
                _uiState.update { it.copy(promptTokens = tokens) }

                val start = timeSource.markNow()
                client.generateContentStream(prompt).collect { text ->
                    _uiState.update {
                        it.copy(
                            reply = it.reply.orEmpty() + text,
                            ttft = it.ttft ?: start.elapsedNow(),
                        )
                    }
                }
                val total = start.elapsedNow()
                _uiState.update { it.copy(isStreaming = false, total = total) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(isStreaming = false, error = e.message ?: e.toString()) }
            }
        }
    }

    /** Stops the current stream and keeps whatever text has arrived so far. */
    fun cancel() {
        if (!_uiState.value.isStreaming) return
        streamJob?.cancel()
        streamJob = null
        _uiState.update { it.copy(isStreaming = false, cancelled = true) }
    }

    companion object {
        // Flash-Lite model from https://firebase.google.com/docs/ai-logic/models.
        // gemini-2.5-flash (from the Day 1 task) is no longer available to new projects;
        // gemini-3.8-flash was returning "high demand" / "Deadline expired" on 2026-12-01.
        internal const val MODEL_NAME = "gemini-3.5-flash-lite"
    }
}

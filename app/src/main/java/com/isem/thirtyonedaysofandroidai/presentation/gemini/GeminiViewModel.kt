package com.isem.thirtyonedaysofandroidai.presentation.gemini

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.isem.thirtyonedaysofandroidai.domain.AiError
import com.isem.thirtyonedaysofandroidai.domain.Connectivity
import com.isem.thirtyonedaysofandroidai.domain.GeminiClient
import com.isem.thirtyonedaysofandroidai.domain.aiError
import com.isem.thirtyonedaysofandroidai.domain.withRetry
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.random.Random
import kotlin.time.Duration
import kotlin.time.TimeSource

data class GeminiUiState(
    val isStreaming: Boolean = false,
    val reply: String? = null,
    val promptTokens: Int? = null,
    val ttft: Duration? = null,
    val total: Duration? = null,
    val cancelled: Boolean = false,
    /** Set while a temporary error waits for the next try ("Trying again…"). */
    val retrying: AiError? = null,
    val error: AiError? = null,
)

// The client and connectivity come from Koin (see di/AppModules.kt); tests pass fakes.
class GeminiViewModel(
    private val client: GeminiClient,
    private val connectivity: Connectivity,
    private val timeSource: TimeSource = TimeSource.Monotonic,
    private val random: Random = Random.Default,
) : ViewModel() {

    private val _uiState = MutableStateFlow(GeminiUiState())
    val uiState: StateFlow<GeminiUiState> = _uiState.asStateFlow()

    private var streamJob: Job? = null
    private var lastPrompt: String? = null

    fun send(prompt: String) {
        if (prompt.isBlank() || _uiState.value.isStreaming) return
        lastPrompt = prompt
        // Offline fails at once, without calling the model.
        if (!connectivity.isOnline()) {
            _uiState.value = GeminiUiState(error = AiError.OFFLINE)
            return
        }

        _uiState.value = GeminiUiState(isStreaming = true)
        streamJob = viewModelScope.launch {
            try {
                // Separate request, so it runs before the timer and does not inflate TTFT.
                val tokens = withRetry(random = random, onRetry = ::showRetry) { client.countTokens(prompt) }
                _uiState.update { it.copy(promptTokens = tokens, retrying = null) }

                var start = timeSource.markNow()
                // A stream that has shown text can't start over, so only an empty one is retried.
                withRetry(random = random, onRetry = ::showRetry, canRetry = { _uiState.value.reply == null }) {
                    start = timeSource.markNow()
                    client.generateContentStream(prompt).collect { text ->
                        _uiState.update {
                            it.copy(
                                reply = it.reply.orEmpty() + text,
                                ttft = it.ttft ?: start.elapsedNow(),
                                retrying = null,
                            )
                        }
                    }
                }
                val total = start.elapsedNow()
                _uiState.update { it.copy(isStreaming = false, total = total, retrying = null) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(isStreaming = false, retrying = null, error = e.aiError()) }
            }
        }
    }

    /** Sends the last prompt again (the Retry button on the error card). */
    fun retry() {
        lastPrompt?.let(::send)
    }

    private fun showRetry(error: AiError) = _uiState.update { it.copy(retrying = error) }

    /** Stops the current stream and keeps whatever text has arrived so far. */
    fun cancel() {
        if (!_uiState.value.isStreaming) return
        streamJob?.cancel()
        streamJob = null
        _uiState.update { it.copy(isStreaming = false, cancelled = true, retrying = null) }
    }
}

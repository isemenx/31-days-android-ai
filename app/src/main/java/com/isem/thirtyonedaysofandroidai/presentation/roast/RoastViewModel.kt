package com.isem.thirtyonedaysofandroidai.presentation.roast

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.isem.thirtyonedaysofandroidai.domain.AiError
import com.isem.thirtyonedaysofandroidai.domain.Connectivity
import com.isem.thirtyonedaysofandroidai.domain.GeminiClient
import com.isem.thirtyonedaysofandroidai.domain.GeminiClientFactory
import com.isem.thirtyonedaysofandroidai.domain.RoastResult
import com.isem.thirtyonedaysofandroidai.domain.Style
import com.isem.thirtyonedaysofandroidai.domain.aiError
import com.isem.thirtyonedaysofandroidai.domain.parseRoast
import com.isem.thirtyonedaysofandroidai.domain.withRetry
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.random.Random

data class RoastUiState(
    val style: Style = Style.EXAMPLES,
    val isStreaming: Boolean = false,
    /** The code that was sent; shown at the top of the Roast Card. */
    val code: String? = null,
    val reply: String? = null,
    /** Set once the stream is done and the reply follows the Roast / Fix / Score format. */
    val card: RoastResult? = null,
    val cancelled: Boolean = false,
    /** Set while a temporary error waits for the next try ("Trying again…"). */
    val retrying: AiError? = null,
    val error: AiError? = null,
)

// The factory and connectivity come from Koin (see di/AppModules.kt); tests pass fakes.
class RoastViewModel(
    private val clientFactory: GeminiClientFactory,
    private val connectivity: Connectivity,
    private val random: Random = Random.Default,
) : ViewModel() {

    private val _uiState = MutableStateFlow(RoastUiState())
    val uiState: StateFlow<RoastUiState> = _uiState.asStateFlow()

    // Each style has its own system instruction, so its own model. Created once, then reused.
    private val clients = mutableMapOf<Style, GeminiClient>()
    private var streamJob: Job? = null
    private var lastCode: String? = null

    fun setStyle(style: Style) {
        if (_uiState.value.isStreaming) return
        _uiState.update { it.copy(style = style) }
    }

    fun roast(code: String) {
        val state = _uiState.value
        if (code.isBlank() || state.isStreaming) return

        lastCode = code
        // Offline fails at once, without calling the model.
        if (!connectivity.isOnline()) {
            _uiState.value = RoastUiState(style = state.style, code = code, error = AiError.OFFLINE)
            return
        }

        val client = clients.getOrPut(state.style) { clientFactory.create(state.style) }
        _uiState.value = RoastUiState(style = state.style, isStreaming = true, code = code)
        streamJob = viewModelScope.launch {
            try {
                // A stream that has shown text can't start over, so only an empty one is retried.
                withRetry(random = random, onRetry = ::showRetry, canRetry = { _uiState.value.reply == null }) {
                    client.generateContentStream(code).collect { text ->
                        _uiState.update { it.copy(reply = it.reply.orEmpty() + text, retrying = null) }
                    }
                }
                _uiState.update {
                    it.copy(isStreaming = false, retrying = null, card = parseRoast(it.reply.orEmpty()))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(isStreaming = false, retrying = null, error = e.aiError()) }
            }
        }
    }

    /** Roasts the last code again (the Retry button on the error card). */
    fun retry() {
        lastCode?.let(::roast)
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

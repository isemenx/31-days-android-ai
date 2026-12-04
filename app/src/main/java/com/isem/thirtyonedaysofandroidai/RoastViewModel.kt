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

data class RoastUiState(
    val style: Style = Style.EXAMPLES,
    val isStreaming: Boolean = false,
    /** The code that was sent; shown at the top of the Roast Card. */
    val code: String? = null,
    val reply: String? = null,
    /** Set once the stream is done and the reply follows the Roast / Fix / Score format. */
    val card: RoastResult? = null,
    val cancelled: Boolean = false,
    val error: String? = null,
)

// All parameters have defaults, so the JVM also gets the no-arg constructor that viewModel() needs.
class RoastViewModel(
    private val clientFor: (Style) -> GeminiClient = { FirebaseGeminiClient(modelFor(it)) },
) : ViewModel() {

    private val _uiState = MutableStateFlow(RoastUiState())
    val uiState: StateFlow<RoastUiState> = _uiState.asStateFlow()

    // Each style has its own system instruction, so its own model. Created once, then reused.
    private val clients = mutableMapOf<Style, GeminiClient>()
    private var streamJob: Job? = null

    fun setStyle(style: Style) {
        if (_uiState.value.isStreaming) return
        _uiState.update { it.copy(style = style) }
    }

    fun roast(code: String) {
        val state = _uiState.value
        if (code.isBlank() || state.isStreaming) return

        val client = clients.getOrPut(state.style) { clientFor(state.style) }
        _uiState.value = RoastUiState(style = state.style, isStreaming = true, code = code)
        streamJob = viewModelScope.launch {
            try {
                client.generateContentStream(code).collect { text ->
                    _uiState.update { it.copy(reply = it.reply.orEmpty() + text) }
                }
                _uiState.update {
                    it.copy(isStreaming = false, card = parseRoast(it.reply.orEmpty()))
                }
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
}

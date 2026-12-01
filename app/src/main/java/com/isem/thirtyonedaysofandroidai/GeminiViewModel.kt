package com.isem.thirtyonedaysofandroidai

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.GenerativeBackend
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class GeminiUiState(
    val isLoading: Boolean = false,
    val reply: String? = null,
    val promptTokens: Int? = null,
    val error: String? = null,
)

class GeminiViewModel : ViewModel() {

    // Created once per ViewModel. The Gemini API key lives in Firebase, not in the app.
    private val model = Firebase.ai(backend = GenerativeBackend.googleAI())
        .generativeModel(MODEL_NAME)

    private val _uiState = MutableStateFlow(GeminiUiState())
    val uiState: StateFlow<GeminiUiState> = _uiState.asStateFlow()

    fun send(prompt: String) {
        if (prompt.isBlank() || _uiState.value.isLoading) return

        _uiState.update { it.copy(isLoading = true, error = null) }
        viewModelScope.launch {
            try {
                val tokens = model.countTokens(prompt).totalTokens
                val reply = model.generateContent(prompt).text
                _uiState.value = GeminiUiState(reply = reply.orEmpty(), promptTokens = tokens)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(isLoading = false, error = e.message ?: e.toString()) }
            }
        }
    }

    private companion object {
        // Flash-Lite model from https://firebase.google.com/docs/ai-logic/models.
        // gemini-2.5-flash (from the Day 1 task) is no longer available to new projects;
        // gemini-3.8-flash was returning "high demand" / "Deadline expired" on 2026-12-01.
        const val MODEL_NAME = "gemini-3.5-flash-lite"
    }
}

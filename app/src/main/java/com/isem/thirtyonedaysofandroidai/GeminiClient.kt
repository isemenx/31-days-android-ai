package com.isem.thirtyonedaysofandroidai

import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.GenerativeBackend
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** The slice of the Gemini model the app uses. Lets tests swap in a fake. */
interface GeminiClient {
    suspend fun countTokens(prompt: String): Int

    /** Emits the text of each chunk as it arrives; completes when the reply is done. */
    fun generateContentStream(prompt: String): Flow<String>
}

class FirebaseGeminiClient(modelName: String) : GeminiClient {

    // The Gemini API key lives in Firebase, not in the app.
    private val model = Firebase.ai(backend = GenerativeBackend.googleAI())
        .generativeModel(modelName)

    override suspend fun countTokens(prompt: String): Int =
        model.countTokens(prompt).totalTokens

    // A chunk can carry only metadata (e.g. the finish reason) and no text.
    override fun generateContentStream(prompt: String): Flow<String> =
        model.generateContentStream(prompt).map { it.text.orEmpty() }
}

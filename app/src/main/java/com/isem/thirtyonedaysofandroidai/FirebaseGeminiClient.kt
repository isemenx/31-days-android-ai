package com.isem.thirtyonedaysofandroidai

import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.GenerativeBackend
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** [GeminiClient] backed by a Firebase AI Logic [GenerativeModel]. */
class FirebaseGeminiClient(private val model: GenerativeModel) : GeminiClient {

    // The Gemini API key lives in Firebase, not in the app.
    constructor(modelName: String) : this(
        Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(modelName),
    )

    override suspend fun countTokens(prompt: String): Int =
        model.countTokens(prompt).totalTokens

    // A chunk can carry only metadata (e.g. the finish reason) and no text.
    override fun generateContentStream(prompt: String): Flow<String> =
        model.generateContentStream(prompt).map { it.text.orEmpty() }
}

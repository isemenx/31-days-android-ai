package com.isem.thirtyonedaysofandroidai.data

import com.google.firebase.ai.GenerativeModel
import com.isem.thirtyonedaysofandroidai.domain.GeminiClient
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map

/** [GeminiClient] backed by a Firebase AI Logic [GenerativeModel]. */
class FirebaseGeminiClient(private val model: GenerativeModel) : GeminiClient {

    // The Gemini API key lives in Firebase, not in the app.
    // Failures reach the domain as AiException (see Safe.kt).
    constructor() : this(safeModel())

    override suspend fun countTokens(prompt: String): Int =
        firebaseCall { model.countTokens(prompt).totalTokens }

    // A chunk can carry only metadata (e.g. the finish reason) and no text.
    override fun generateContentStream(prompt: String): Flow<String> =
        model.generateContentStream(prompt)
            .map { it.text.orEmpty() }
            .catch { throw it.toAiException() }
}

// Flash-Lite model from https://firebase.google.com/docs/ai-logic/models.
// gemini-2.5-flash (from the Day 1 task) is no longer available to new projects;
// gemini-3.8-flash was returning "high demand" / "Deadline expired" on 2026-12-01.
const val MODEL_NAME = "gemini-3.5-flash-lite"

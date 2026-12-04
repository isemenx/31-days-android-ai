package com.isem.thirtyonedaysofandroidai.domain

import kotlinx.coroutines.flow.Flow

/** The slice of the Gemini model the app uses. Lets tests swap in a fake. */
interface GeminiClient {
    suspend fun countTokens(prompt: String): Int

    /** Emits the text of each chunk as it arrives; completes when the reply is done. */
    fun generateContentStream(prompt: String): Flow<String>
}

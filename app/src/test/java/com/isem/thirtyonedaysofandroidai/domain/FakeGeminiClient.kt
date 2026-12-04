package com.isem.thirtyonedaysofandroidai.domain

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

/**
 * In-memory [GeminiClient]. Each stream is driven by the test: [emit] a chunk,
 * then [complete] or [fail] it. [countTokens] answers immediately with [tokens],
 * unless [holdCountTokens] is set; then it waits for [releaseCountTokens].
 */
class FakeGeminiClient : GeminiClient {

    var tokens = 7
    var countTokensError: Exception? = null
    var holdCountTokens = false

    val countTokensPrompts = mutableListOf<String>()
    val streamPrompts = mutableListOf<String>()

    private var pendingCount: CompletableDeferred<Unit>? = null
    private var stream: Channel<String>? = null

    override suspend fun countTokens(prompt: String): Int {
        countTokensPrompts += prompt
        if (holdCountTokens) {
            CompletableDeferred<Unit>().also { pendingCount = it }.await()
        }
        countTokensError?.let { throw it }
        return tokens
    }

    override fun generateContentStream(prompt: String): Flow<String> = flow {
        streamPrompts += prompt
        val channel = Channel<String>(Channel.UNLIMITED).also { stream = it }
        for (text in channel) emit(text)
    }

    fun releaseCountTokens() {
        checkNotNull(pendingCount) { "countTokens is not waiting" }.complete(Unit)
    }

    fun emit(text: String) {
        checkNotNull(stream) { "no stream is open" }.trySend(text)
    }

    fun complete() {
        checkNotNull(stream) { "no stream is open" }.close()
    }

    fun fail(error: Exception) {
        checkNotNull(stream) { "no stream is open" }.close(error)
    }
}

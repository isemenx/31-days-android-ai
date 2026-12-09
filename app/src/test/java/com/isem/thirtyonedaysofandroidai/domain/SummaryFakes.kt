package com.isem.thirtyonedaysofandroidai.domain

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.flow

/** Gemini Nano for tests: [ready] answers ensureReady, [pieces] stream, then [failWith] (if set) is thrown. */
class FakeNano(
    var ready: suspend ((Float) -> Unit) -> Boolean = { true },
) : OnDeviceSummarizer {
    var pieces = listOf("* One\n", "* Two")
    var failWith: Throwable? = null
    var calls = 0
    var closed = false
    /** When set, the stream waits here after the first piece, so a test can cancel it mid-way. */
    var hold: CompletableDeferred<Unit>? = null

    override suspend fun ensureReady(onProgress: (Float) -> Unit) = ready(onProgress)

    override fun summarize(text: String): Flow<String> = flow {
        calls++
        pieces.forEachIndexed { i, piece ->
            emit(piece)
            if (i == 0) hold?.await()
        }
        failWith?.let { throw it }
    }

    override fun close() {
        closed = true
    }
}

/** The cloud for tests: streams [pieces], or throws [failWith] before any text. */
class FakeCloud : CloudSummarizer {
    var pieces = listOf("* Cloud one\n", "* Cloud two")
    var failWith: Throwable? = null
    var calls = 0

    override fun summarize(text: String): Flow<String> = flow {
        calls++
        failWith?.let { throw it }
        pieces.forEach { emit(it) }
    }
}

/** An article long enough to summarise (the course blocks anything under 400 characters). */
val article = "A sentence about phones. ".repeat(20)

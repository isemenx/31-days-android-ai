package com.isem.thirtyonedaysofandroidai.domain

import kotlinx.coroutines.flow.Flow
import java.io.File

/**
 * Day 10: an open model that runs on the phone itself (LiteRT-LM in `data/LocalLlm.kt`).
 * The course's `LocalLlm` API, so the ViewModel can be tested with a fake.
 */
interface OnDeviceLlm {
    /** "GPU" or "CPU" once loaded, "none" before. */
    val backend: String

    /** Loads the model once: GPU first, then CPU. Returns the load time in ms. */
    suspend fun load(model: File): Long

    /**
     * Forgets the chat history. The model stays loaded. [Sampling.GREEDY] (Day 11's bench) always
     * takes the top token and answers briefly, so every run gives the same reply.
     */
    fun newChat(sampling: Sampling = Sampling.CHAT)

    /** Streams the reply, piece by piece. */
    fun send(text: String): Flow<String>

    fun close()
}

/** Time to the first piece, and the decode speed after it. */
data class ReplyStats(val firstTokenMs: Long, val tokensPerSecond: Double)

/** Gemma's tokens are about four characters long: close enough to compare CPU with GPU, or two models. */
const val CHARS_PER_TOKEN = 4.0

/**
 * The course's `sendMeasured`: time to first token is when the first piece arrives; decode speed is
 * the rest, characters ÷ 4 tokens divided by the seconds after the first piece. [now] is
 * `SystemClock.elapsedRealtime` in the app. A reply with no pieces has no first token: its time is
 * the whole wait and its speed 0.
 */
suspend fun OnDeviceLlm.sendMeasured(text: String, now: () -> Long, onPiece: (String) -> Unit): ReplyStats {
    val sent = now()
    var first: Long? = null
    var chars = 0
    send(text).collect { piece ->
        if (first == null) first = now()
        chars += piece.length
        onPiece(piece)
    }
    val firstAt = first ?: return ReplyStats(firstTokenMs = now() - sent, tokensPerSecond = 0.0)
    val decodeSeconds = (now() - firstAt).coerceAtLeast(1) / 1000.0
    return ReplyStats(firstTokenMs = firstAt - sent, tokensPerSecond = (chars / CHARS_PER_TOKEN) / decodeSeconds)
}

package com.isem.thirtyonedaysofandroidai.domain

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlin.random.Random

// Day 7 "Production-safe, then ship", from the course's Safe.kt. The domain knows what went wrong and
// whether to try again; the words a user reads live in strings.xml (see presentation/components/AiErrorText.kt).

/** What went wrong with a model call. [retry] marks the temporary ones that are worth trying again. */
enum class AiError(val retry: Boolean) {
    OFFLINE(retry = true),
    QUOTA(retry = true),
    SERVER_BUSY(retry = true),
    TIMEOUT(retry = true),
    BLOCKED(retry = false),
    STOPPED(retry = false),
    NOT_SET_UP(retry = false),
    UNKNOWN(retry = false),
}

/** A model call that failed for a known reason. The data layer turns Firebase exceptions into this. */
class AiException(val error: AiError, cause: Throwable? = null) : Exception(error.name, cause)

/** The [AiError] behind any failure; anything the data layer didn't sort is [AiError.UNKNOWN]. */
fun Throwable.aiError(): AiError = (this as? AiException)?.error ?: AiError.UNKNOWN

/**
 * Runs [block] up to [times] times. Temporary errors wait 1 s, then 2 s, plus up to 250 ms of jitter;
 * [onRetry] hears about each wait so the screen can say "Trying again…". Permanent errors and
 * cancellation are thrown straight away, and so is anything once [canRetry] says no (a stream that
 * has already shown text can't start over).
 */
suspend fun <T> withRetry(
    times: Int = 3,
    random: Random = Random.Default,
    onRetry: (AiError) -> Unit = {},
    canRetry: () -> Boolean = { true },
    block: suspend () -> T,
): T {
    var wait = 1_000L
    repeat(times - 1) {
        try {
            return block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            val error = e.aiError()
            if (!error.retry || !canRetry()) throw e
            onRetry(error)
            delay(wait + random.nextLong(250))
            wait *= 2
        }
    }
    return block()
}

/** Whether the phone has a network right now, checked before a request so offline fails at once. */
fun interface Connectivity {
    fun isOnline(): Boolean
}

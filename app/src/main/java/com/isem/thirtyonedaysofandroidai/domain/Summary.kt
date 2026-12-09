package com.isem.thirtyonedaysofandroidai.domain

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

// Day 9 "Ready-made on-device AI", from the course's Router.kt. The domain decides where a summary
// runs and what to do when Gemini Nano fails; the words a user reads live in strings.xml.

/** Gemini Nano summarising on the phone (ML Kit GenAI). */
interface OnDeviceSummarizer {
    /** true when Nano is ready; false when this phone can't run it. [onProgress] hears 0..1 while it downloads. */
    suspend fun ensureReady(onProgress: (Float) -> Unit): Boolean

    /** The summary as it streams. Stopping the collection cancels the request. */
    fun summarize(text: String): Flow<String>

    fun close()
}

/** The same job in the cloud, with the same shape: up to three bullets starting with "* ". */
fun interface CloudSummarizer {
    fun summarize(text: String): Flow<String>
}

/** Gemini Nano failed with this ML Kit error code. The data layer turns GenAiException into this. */
class OnDeviceException(val code: Int, cause: Throwable? = null) : Exception("On-device error $code", cause)

/** ML Kit's GenAiException.ErrorCode values the router cares about. */
object NanoErrorCode {
    const val BUSY = 9
    const val REQUEST_TOO_LARGE = 12
    // Only in genai-common 1.0.0; genai-summarization 1.0.0-beta1 pulls beta1, which doesn't name them.
    const val PER_APP_BATTERY_USE_QUOTA_EXCEEDED = 27
    const val BACKGROUND_USE_BLOCKED = 30
}

/** Why a summary goes to the cloud. */
sealed interface CloudReason {
    data object NoNano : CloudReason
    data object TooLong : CloudReason
    data object NanoBusy : CloudReason
    data object NanoQuota : CloudReason
    data object NanoTooLarge : CloudReason
    data class NanoError(val code: Int) : CloudReason
}

/** Why nothing is called at all. */
sealed interface BlockReason {
    data object TooShort : BlockReason
    data class CloudOff(val reason: CloudReason) : BlockReason
}

sealed interface Route {
    data object OnDevice : Route
    data class Cloud(val why: CloudReason) : Route
    data class Blocked(val why: BlockReason) : Route
}

const val MIN_CHARS = 400
const val MAX_ON_DEVICE_TOKENS = 3_500

/** The course's rough rule: about four characters per token. */
fun estimateTokens(text: String) = text.length / 4

/** Decides before the call: too short is blocked, no Nano or too long goes to the cloud if it's allowed. */
fun chooseRoute(text: String, nanoReady: Boolean, cloudAllowed: Boolean): Route {
    if (text.length < MIN_CHARS) return Route.Blocked(BlockReason.TooShort)
    val why = when {
        !nanoReady -> CloudReason.NoNano
        estimateTokens(text) > MAX_ON_DEVICE_TOKENS -> CloudReason.TooLong
        else -> return Route.OnDevice
    }
    return if (cloudAllowed) Route.Cloud(why) else Route.Blocked(BlockReason.CloudOff(why))
}

/** Where the text on screen came from. */
sealed interface SummarySource {
    data object OnDevice : SummarySource
    data class Cloud(val why: CloudReason) : SummarySource
}

sealed interface Event {
    data class Source(val source: SummarySource) : Event
    data class Piece(val text: String) : Event
    /** Nano failed part-way: clear the half-written text before the cloud starts. */
    data object Reset : Event
}

/**
 * The cloud reason for a Nano failure, or null when the text must stay on the phone.
 * BACKGROUND_USE_BLOCKED is not a reason to send text away: try again when the user comes back.
 */
fun fallbackReason(code: Int): CloudReason? = when (code) {
    NanoErrorCode.BACKGROUND_USE_BLOCKED -> null
    NanoErrorCode.BUSY -> CloudReason.NanoBusy
    NanoErrorCode.PER_APP_BATTERY_USE_QUOTA_EXCEEDED -> CloudReason.NanoQuota
    NanoErrorCode.REQUEST_TOO_LARGE -> CloudReason.NanoTooLarge
    else -> CloudReason.NanoError(code)
}

/**
 * Starts on the phone; if Nano fails and the cloud is allowed, clears the text and asks the cloud.
 * [cloudAllowed] is read when Nano fails, not when the summary starts: the user may turn the cloud off meanwhile.
 */
fun summarizeWithFallback(
    text: String,
    nano: OnDeviceSummarizer,
    cloud: CloudSummarizer,
    cloudAllowed: () -> Boolean,
): Flow<Event> = flow {
    emit(Event.Source(SummarySource.OnDevice))
    try {
        nano.summarize(text).collect { emit(Event.Piece(it)) }
    } catch (e: OnDeviceException) {
        val why = fallbackReason(e.code)
        if (why == null || !cloudAllowed()) throw e
        emit(Event.Reset)
        emit(Event.Source(SummarySource.Cloud(why)))
        cloud.summarize(text).collect { emit(Event.Piece(it)) }
    }
}

/** The bullets in a streamed summary: one per line, without the "* ", "- " or "• " marker. */
fun bulletsOf(summary: String): List<String> =
    summary.lines()
        .map { it.trim().removePrefix("* ").removePrefix("- ").removePrefix("• ").trim() }
        // A marker that has streamed in without its text yet.
        .filter { it.isNotEmpty() && it !in markers }

private val markers = setOf("*", "-", "•")

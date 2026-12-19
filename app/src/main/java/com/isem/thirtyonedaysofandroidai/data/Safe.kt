package com.isem.thirtyonedaysofandroidai.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.ContentBlockedException
import com.google.firebase.ai.type.FinishReason
import com.google.firebase.ai.type.GenerationConfig
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.type.HarmBlockThreshold
import com.google.firebase.ai.type.HarmCategory
import com.google.firebase.ai.type.InvalidAPIKeyException
import com.google.firebase.ai.type.PromptBlockedException
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestOptions
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ResponseStoppedException
import com.google.firebase.ai.type.SafetySetting
import com.google.firebase.ai.type.Tool
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ServiceDisabledException
import com.isem.thirtyonedaysofandroidai.domain.AiError
import com.isem.thirtyonedaysofandroidai.domain.AiException
import com.isem.thirtyonedaysofandroidai.domain.Connectivity
import kotlinx.coroutines.CancellationException
import java.io.IOException

// Day 7 "Production-safe, then ship", from the course's Safe.kt: the Firebase half.

/** Firebase AI Logic throws a different exception for each problem; this sorts them as the course does. */
fun Throwable.toAiError(): AiError = when {
    // Offline shows up as an IOException somewhere down the cause chain (e.g. UnknownHostException).
    generateSequence(this) { it.cause }.any { it is IOException } -> AiError.OFFLINE
    this is QuotaExceededException -> AiError.QUOTA
    // A wrong model name comes back as a server error "models/… is not found": retrying won't help.
    this is ServerException && message.orEmpty().contains("not found", ignoreCase = true) -> AiError.NOT_SET_UP
    this is ServerException -> AiError.SERVER_BUSY
    this is RequestTimeoutException -> AiError.TIMEOUT
    this is PromptBlockedException || this is ContentBlockedException -> AiError.BLOCKED
    // The safety settings below stop a harmful reply with finish reason SAFETY: that is a block, not a cut-off.
    this is ResponseStoppedException && response.candidates.firstOrNull()?.finishReason in blockedReasons -> AiError.BLOCKED
    this is ResponseStoppedException -> AiError.STOPPED
    this is InvalidAPIKeyException || this is ServiceDisabledException -> AiError.NOT_SET_UP
    else -> AiError.UNKNOWN
}

private val blockedReasons = setOf(FinishReason.SAFETY, FinishReason.BLOCKLIST, FinishReason.PROHIBITED_CONTENT, FinishReason.SPII)

/** Wraps a failure for the domain. Cancellation and already sorted failures pass through unchanged. */
fun Throwable.toAiException(): Throwable =
    if (this is CancellationException || this is AiException) this else AiException(toAiError(), this)

/** Runs a Firebase call and rethrows its failure as an [AiException]. */
internal suspend fun <T> firebaseCall(block: suspend () -> T): T =
    try {
        block()
    } catch (e: Throwable) {
        throw e.toAiException()
    }

// Gemini's own filters are off by default, so a harmful prompt got a polite refusal at best.
// Blocking medium and high harm makes such a prompt fail with PromptBlockedException instead.
private val safetySettings = listOf(
    HarmCategory.HARASSMENT,
    HarmCategory.HATE_SPEECH,
    HarmCategory.SEXUALLY_EXPLICIT,
    HarmCategory.DANGEROUS_CONTENT,
).map { SafetySetting(it, HarmBlockThreshold.MEDIUM_AND_ABOVE) }

/**
 * Every model in the app: a 30-second timeout and the safety settings above. The name comes from
 * [modelName], which a debug build can swap for a wrong one to test that failure.
 */
fun safeModel(
    systemInstruction: Content? = null,
    generationConfig: GenerationConfig? = null,
    tools: List<Tool>? = null,
): GenerativeModel =
    Firebase.ai(backend = GenerativeBackend.googleAI())
        .generativeModel(
            modelName = modelName(),
            generationConfig = generationConfig,
            safetySettings = safetySettings,
            tools = tools,
            systemInstruction = systemInstruction,
            requestOptions = RequestOptions(timeoutInMillis = 30_000),
        )

/** [Connectivity] from the system: a network that says it reaches the internet. */
class AndroidConnectivity(context: Context) : Connectivity {
    private val manager = context.getSystemService(ConnectivityManager::class.java)

    override fun isOnline(): Boolean {
        val network = manager.activeNetwork ?: return false
        return manager.getNetworkCapabilities(network)
            ?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
    }
}

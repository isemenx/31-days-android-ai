package com.isem.thirtyonedaysofandroidai.data

import android.content.Context
import android.util.Log
import com.google.firebase.ai.GenerativeModel
import com.google.mlkit.genai.common.DownloadCallback
import com.google.mlkit.genai.common.FeatureStatus
import com.google.mlkit.genai.common.GenAiException
import com.google.mlkit.genai.summarization.Summarization
import com.google.mlkit.genai.summarization.SummarizationRequest
import com.google.mlkit.genai.summarization.SummarizerOptions
import com.isem.thirtyonedaysofandroidai.domain.CloudSummarizer
import com.isem.thirtyonedaysofandroidai.domain.OnDeviceException
import com.isem.thirtyonedaysofandroidai.domain.OnDeviceSummarizer
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.guava.await
import java.util.concurrent.ExecutionException

// Day 9 "Ready-made on-device AI": the course's NanoSummarizer and cloud fallback.

const val SUMMARY_TAG = "Summary"

/**
 * From the course: Gemini Nano through ML Kit GenAI Summarization. [ensureReady] checks, downloads
 * with progress if needed, then warms the engine. [summarize] turns the streaming callback into a
 * Flow and cancels the request if the screen stops listening. ML Kit failures reach the domain as
 * [OnDeviceException] with ML Kit's error code.
 */
class NanoSummarizer(context: Context) : OnDeviceSummarizer {
    private val client = Summarization.getClient(
        SummarizerOptions.builder(context)
            .setInputType(SummarizerOptions.InputType.ARTICLE)
            .setOutputType(SummarizerOptions.OutputType.THREE_BULLETS)
            .setLanguage(SummarizerOptions.Language.ENGLISH)
            .build()
    )

    override suspend fun ensureReady(onProgress: (Float) -> Unit): Boolean {
        val status = client.checkFeatureStatus().await()
        Log.d(SUMMARY_TAG, "checkFeatureStatus: $status")
        when (status) {
            FeatureStatus.AVAILABLE -> Unit
            FeatureStatus.DOWNLOADABLE, FeatureStatus.DOWNLOADING -> download(onProgress)
            else -> return false
        }
        client.prepareInferenceEngine().await()
        return true
    }

    private suspend fun download(onProgress: (Float) -> Unit) {
        var total = 0L
        client.downloadFeature(object : DownloadCallback {
            override fun onDownloadStarted(bytesToDownload: Long) { total = bytesToDownload }
            override fun onDownloadProgress(totalBytesDownloaded: Long) {
                if (total > 0) onProgress(totalBytesDownloaded.toFloat() / total)
            }
            override fun onDownloadCompleted() = onProgress(1f)
            override fun onDownloadFailed(e: GenAiException) = Unit // the await below throws
        }).await()
    }

    override fun summarize(text: String): Flow<String> = callbackFlow {
        val request = SummarizationRequest.builder(text).build()
        val future = client.runInference(request) { piece -> trySend(piece) }
        future.addListener({
            try {
                future.get()
                close()
            } catch (e: Exception) {
                close((e as? ExecutionException)?.cause ?: e)
            }
        }, Runnable::run)
        awaitClose { future.cancel(true) }
    }
        // trySend drops a piece when a bounded buffer is full (a slow main thread), so nothing may bound it.
        .buffer(Channel.UNLIMITED)
        .catch { e ->
            Log.d(SUMMARY_TAG, "runInference failed: $e")
            throw if (e is GenAiException) OnDeviceException(e.errorCode, e) else e
        }

    override fun close() = client.close()
}

/** The course's cloud instruction: the same shape as Nano's THREE_BULLETS output. */
internal fun cloudSummaryPrompt(text: String) =
    "Summarise this in up to three short bullets. Start each bullet with \"* \". " +
        "Use only facts from the text.\n\n" + text

/** From the course: the same job in the cloud, built like every other model (Day 7's safeModel). */
class FirebaseCloudSummarizer(private val model: GenerativeModel = safeModel()) : CloudSummarizer {
    override fun summarize(text: String): Flow<String> =
        model.generateContentStream(cloudSummaryPrompt(text))
            .map { it.text.orEmpty() }
            .catch { throw it.toAiException() }
}

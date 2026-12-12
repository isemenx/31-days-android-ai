package com.isem.thirtyonedaysofandroidai.data

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.isem.thirtyonedaysofandroidai.R
import com.isem.thirtyonedaysofandroidai.domain.DownloadError
import com.isem.thirtyonedaysofandroidai.domain.DownloadStatus
import com.isem.thirtyonedaysofandroidai.domain.DownloadWork
import com.isem.thirtyonedaysofandroidai.domain.ModelDownloader
import com.isem.thirtyonedaysofandroidai.domain.ModelSpec
import com.isem.thirtyonedaysofandroidai.domain.WorkStage
import com.isem.thirtyonedaysofandroidai.domain.downloadStateOf
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

const val DOWNLOAD_TAG = "ModelDownload"
const val WORK = "model-download"

/**
 * Gemma 4 E2B (Day 11's pick), straight from Hugging Face: not gated, Apache 2.0, and the link
 * answers Range requests through its CDN redirect. Size and hash from `ls -l` and `shasum -a 256`.
 * The URL names a commit, not `main`: an upstream re-upload would otherwise fail every install as damaged.
 */
val MODEL = ModelSpec(
    url = "https://huggingface.co/litert-community/gemma-4-E2B-it-litert-lm/resolve/0cf3bf1bda4b23e529296ca85ea8ba97807e027c/gemma-4-E2B-it.litertlm",
    sha256 = "181938105e0eefd105961417e8da75903eacda102c4fce9ce90f50b97139a63c",
    sizeBytes = 2_588_147_712L,
    fileName = "gemma-4-E2B-it.litertlm",
)

/** The same folder Days 10–11 read, so the chat and the bench find the downloaded model. */
fun modelFile(context: Context): File = File(modelsFolder(context), MODEL.fileName)

private const val TAG_WIFI_ONLY = "wifi-only"
private const val TAG_ANY_NETWORK = "any-network"
private const val KEY_DONE = "done"
private const val KEY_STAGE = "stage"
private const val STAGE_CHECKING = "checking"
private const val KEY_ERROR = "error"
private const val KEY_NEEDED_MB = "neededMb"
private const val KEY_MESSAGE = "message"
private const val ERROR_SPACE = "space"
private const val ERROR_DAMAGED = "damaged"
private const val ERROR_NETWORK = "network"
private const val CHANNEL = "model"
private const val NOTIFICATION_ID = 42
private const val LOG_EVERY_BYTES = 100_000_000L
private const val MAX_TRIES = 5

// After REPLACE the old worker leaves its read loop only at the next ensureActive(), so for a
// moment two workers could append to the same .part file. They run in one process: a lock keeps
// the new one waiting until the old one has closed the file.
private val partLock = Mutex()

/** The course's worker: checks space, resumes the .part file, reports every 4 MB, renames only after the hash matches. */
class ModelDownloadWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result = partLock.withLock { downloadAndCheck() }

    private suspend fun downloadAndCheck(): Result {
        val target = modelFile(applicationContext)
        if (target.exists()) return Result.success()
        val part = File(target.parentFile, target.name + ".part")
        val needed = MODEL.sizeBytes - part.length() + 100_000_000L // 100 MB spare
        if (target.parentFile!!.usableSpace < needed) {
            Log.d(DOWNLOAD_TAG, "Not enough space: needs ${needed / 1_000_000} MB, free ${target.parentFile!!.usableSpace / 1_000_000} MB")
            return Result.failure(workDataOf(KEY_ERROR to ERROR_SPACE, KEY_NEEDED_MB to needed / 1_000_000))
        }
        Log.d(DOWNLOAD_TAG, "Try ${runAttemptCount + 1}: have ${part.length() / 1_000_000} MB")
        showNotification(part.length())
        return try {
            download(part)
            setProgress(workDataOf(KEY_STAGE to STAGE_CHECKING))
            val started = System.currentTimeMillis()
            val hash = sha256(part)
            Log.d(DOWNLOAD_TAG, "Hashed in ${System.currentTimeMillis() - started} ms")
            if (hash != MODEL.sha256) {
                Log.d(DOWNLOAD_TAG, "Hash mismatch: deleting the file")
                part.delete()
                return Result.failure(workDataOf(KEY_ERROR to ERROR_DAMAGED))
            }
            if (!part.renameTo(target)) throw IOException("Rename failed")
            Log.d(DOWNLOAD_TAG, "Ready: ${target.length()} bytes")
            Result.success()
        } catch (e: IOException) {
            Log.d(DOWNLOAD_TAG, "Network error on try ${runAttemptCount + 1}: ${e.message}")
            // The course's `runAttemptCount < 5` retries 5 times, 6 tries in all; this stops at 5 tries.
            if (runAttemptCount + 1 < MAX_TRIES) {
                Result.retry()
            } else {
                Result.failure(workDataOf(KEY_ERROR to ERROR_NETWORK, KEY_MESSAGE to e.message.orEmpty()))
            }
        }
    }

    private suspend fun download(part: File) = withContext(Dispatchers.IO) {
        val have = part.length()
        if (have >= MODEL.sizeBytes) return@withContext // already complete: just check it
        val conn = (URL(MODEL.url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 30_000
            if (have > 0) setRequestProperty("Range", "bytes=$have-")
        }
        var done = 0L
        try {
            val append = when (conn.responseCode) {
                206 -> true // resuming
                200 -> false // server ignored Range: start again
                else -> throw IOException("HTTP ${conn.responseCode}")
            }
            done = if (append) have else 0L
            Log.d(DOWNLOAD_TAG, "HTTP ${conn.responseCode}: from ${done / 1_000_000} MB")
            // The screen shows the resume point at once, not 0 until the first 4 MB arrive.
            setProgress(workDataOf(KEY_DONE to done))
            var reported = done
            var logged = done
            conn.inputStream.use { input ->
                FileOutputStream(part, append).use { out ->
                    val buffer = ByteArray(256 * 1024)
                    while (true) {
                        ensureActive()
                        val n = input.read(buffer)
                        if (n < 0) break
                        out.write(buffer, 0, n)
                        done += n
                        if (done - reported >= 4_000_000) {
                            reported = done
                            setProgress(workDataOf(KEY_DONE to done))
                            showNotification(done)
                        }
                        if (done - logged >= LOG_EVERY_BYTES) {
                            logged = done
                            Log.d(DOWNLOAD_TAG, "${done / 1_000_000} MB")
                        }
                    }
                }
            }
            if (done != MODEL.sizeBytes) throw IOException("Got $done of ${MODEL.sizeBytes} bytes")
        } catch (e: CancellationException) {
            Log.d(DOWNLOAD_TAG, "Stopped at ${done / 1_000_000} MB (${part.length()} bytes kept)")
            throw e
        } finally {
            conn.disconnect()
        }
    }

    /**
     * Android 12+ refuses to start a foreground service while the app is in the background, which
     * happens when WorkManager resumes the download after the network comes back. The download then
     * goes on as ordinary work (stopped after 10 minutes and resumed from the .part file).
     */
    private suspend fun showNotification(done: Long) {
        try {
            setForeground(foregroundInfo(done))
        } catch (e: IllegalStateException) {
            Log.d(DOWNLOAD_TAG, "No foreground service: ${e.message}")
        }
    }

    private fun foregroundInfo(done: Long): ForegroundInfo {
        val ctx = applicationContext
        ctx.getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, ctx.getString(R.string.download_channel), NotificationManager.IMPORTANCE_LOW),
        )
        val notification = NotificationCompat.Builder(ctx, CHANNEL)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(ctx.getString(R.string.download_title))
            .setContentText(ctx.getString(R.string.download_progress, done / 1_000_000, MODEL.totalMb))
            .setProgress(100, (done * 100 / MODEL.sizeBytes).toInt(), false)
            .setOngoing(true)
            .addAction(0, ctx.getString(R.string.download_cancel), WorkManager.getInstance(ctx).createCancelPendingIntent(id))
            .build()
        return if (Build.VERSION.SDK_INT >= 29) {
            ForegroundInfo(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            ForegroundInfo(NOTIFICATION_ID, notification)
        }
    }
}

suspend fun sha256(file: File): String = withContext(Dispatchers.IO) {
    val digest = MessageDigest.getInstance("SHA-256")
    file.inputStream().use { input ->
        val buffer = ByteArray(1024 * 1024)
        while (true) {
            val n = input.read(buffer)
            if (n < 0) break
            digest.update(buffer, 0, n)
        }
    }
    digest.digest().joinToString("") { "%02x".format(it) }
}

/** KEEP ignores a second tap; REPLACE re-queues with new constraints and the .part file resumes. */
fun startModelDownload(context: Context, wifiOnly: Boolean, replace: Boolean = false) {
    val request = OneTimeWorkRequestBuilder<ModelDownloadWorker>()
        .setConstraints(
            Constraints.Builder()
                .setRequiredNetworkType(if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED)
                .setRequiresStorageNotLow(true)
                .build(),
        )
        .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
        // The screen reads the network a request waits for from its tag, also after a restart.
        .addTag(if (wifiOnly) TAG_WIFI_ONLY else TAG_ANY_NETWORK)
        .build()
    WorkManager.getInstance(context).enqueueUniqueWork(
        WORK, if (replace) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP, request,
    )
}

/** WorkManager behind the domain's [ModelDownloader]. */
class WorkManagerDownloader(private val context: Context) : ModelDownloader {
    override val spec: ModelSpec = MODEL

    override val status: Flow<DownloadStatus> =
        WorkManager.getInstance(context).getWorkInfosForUniqueWorkFlow(WORK).map { infos ->
            val work = infos.firstOrNull()?.toDownloadWork()
            DownloadStatus(downloadStateOf(modelFile(context).exists(), work, MODEL), work?.wifiOnly)
        }.flowOn(Dispatchers.IO)

    override fun start(wifiOnly: Boolean, replace: Boolean) = startModelDownload(context, wifiOnly, replace)

    override fun cancel() {
        WorkManager.getInstance(context).cancelUniqueWork(WORK)
    }
}

private fun WorkInfo.toDownloadWork() = DownloadWork(
    stage = when (state) {
        WorkInfo.State.ENQUEUED -> WorkStage.ENQUEUED
        WorkInfo.State.BLOCKED -> WorkStage.BLOCKED
        WorkInfo.State.RUNNING -> WorkStage.RUNNING
        WorkInfo.State.SUCCEEDED -> WorkStage.SUCCEEDED
        WorkInfo.State.FAILED -> WorkStage.FAILED
        WorkInfo.State.CANCELLED -> WorkStage.CANCELLED
    },
    wifiOnly = TAG_WIFI_ONLY in tags,
    attempt = runAttemptCount,
    checking = progress.getString(KEY_STAGE) == STAGE_CHECKING,
    doneBytes = progress.getLong(KEY_DONE, 0),
    error = when (outputData.getString(KEY_ERROR)) {
        ERROR_SPACE -> DownloadError.NotEnoughSpace(outputData.getLong(KEY_NEEDED_MB, 0))
        ERROR_DAMAGED -> DownloadError.Damaged
        ERROR_NETWORK -> DownloadError.Network(outputData.getString(KEY_MESSAGE).orEmpty())
        else -> null
    },
)

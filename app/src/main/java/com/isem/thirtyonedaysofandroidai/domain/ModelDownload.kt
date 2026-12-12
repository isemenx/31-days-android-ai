package com.isem.thirtyonedaysofandroidai.domain

import kotlinx.coroutines.flow.Flow

/** Day 12: where the app downloads its model from, and what the finished file must be. */
data class ModelSpec(val url: String, val sha256: String, val sizeBytes: Long, val fileName: String) {
    val totalMb: Long get() = sizeBytes / 1_000_000
}

/** Why a download stopped for good. The screen turns each into text from strings.xml. */
sealed interface DownloadError {
    data class NotEnoughSpace(val neededMb: Long) : DownloadError

    /** The hash didn't match: the file was deleted, so it never loads. */
    data object Damaged : DownloadError

    /** Five tries failed. */
    data class Network(val message: String) : DownloadError

    /** The worker failed without saying why (an exception the course's code doesn't catch). */
    data object Unknown : DownloadError
}

/** The course's `ModelState`, named for the download so it isn't confused with the chat's model card. */
sealed interface DownloadState {
    data object NotDownloaded : DownloadState

    /**
     * Queued, not running. [attempt] 0 means waiting for the network the request needs (Wi-Fi when
     * [wifiOnly]); above 0 it waits to try again after a network error.
     */
    data class Waiting(val wifiOnly: Boolean, val attempt: Int) : DownloadState

    data class Downloading(val doneMb: Long, val totalMb: Long) : DownloadState

    data object Checking : DownloadState

    data object Ready : DownloadState

    data class Failed(val error: DownloadError) : DownloadState
}

/** WorkManager's states, without its classes, so [downloadStateOf] is a plain function. */
enum class WorkStage { ENQUEUED, BLOCKED, RUNNING, SUCCEEDED, FAILED, CANCELLED }

/** What the download's WorkInfo says. */
data class DownloadWork(
    val stage: WorkStage,
    val wifiOnly: Boolean,
    val attempt: Int = 0,
    val checking: Boolean = false,
    val doneBytes: Long = 0,
    val error: DownloadError? = null,
)

/** The course's `modelState` mapping: a file on disk wins, then the work's state. */
fun downloadStateOf(fileExists: Boolean, work: DownloadWork?, spec: ModelSpec): DownloadState = when {
    fileExists -> DownloadState.Ready
    work == null -> DownloadState.NotDownloaded
    work.stage == WorkStage.ENQUEUED || work.stage == WorkStage.BLOCKED -> DownloadState.Waiting(work.wifiOnly, work.attempt)
    work.stage == WorkStage.RUNNING ->
        if (work.checking) DownloadState.Checking else DownloadState.Downloading(work.doneBytes / 1_000_000, spec.totalMb)
    work.stage == WorkStage.FAILED -> DownloadState.Failed(work.error ?: DownloadError.Unknown)
    // Succeeded without a file (deleted since) or cancelled: start again.
    else -> DownloadState.NotDownloaded
}

/** The download's state and, while a request exists, the network it asked for. */
data class DownloadStatus(val state: DownloadState, val requestWifiOnly: Boolean? = null)

/** Starts, watches and cancels the one background download. WorkManager in the app. */
interface ModelDownloader {
    val spec: ModelSpec
    val status: Flow<DownloadStatus>

    /** KEEP ignores a second tap; [replace] re-queues with new constraints, and the partial file resumes. */
    fun start(wifiOnly: Boolean, replace: Boolean = false)

    fun cancel()
}

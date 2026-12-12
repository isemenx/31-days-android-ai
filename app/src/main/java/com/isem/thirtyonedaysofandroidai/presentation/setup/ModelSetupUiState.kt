package com.isem.thirtyonedaysofandroidai.presentation.setup

import com.isem.thirtyonedaysofandroidai.domain.DownloadState

/**
 * [state] is null until WorkManager answers for the first time, so the screen never shows a
 * Download button for a model that is already there. [wifiOnly] is the switch: the user's choice,
 * else the network the current request waits for, else on.
 */
data class ModelSetupUiState(
    val modelName: String,
    val totalMb: Long,
    val state: DownloadState? = null,
    val wifiOnly: Boolean = true,
) {
    val showsWifiSwitch: Boolean
        get() = state is DownloadState.NotDownloaded || state is DownloadState.Waiting ||
            state is DownloadState.Downloading || state is DownloadState.Failed
}

package com.isem.thirtyonedaysofandroidai.presentation.setup

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.isem.thirtyonedaysofandroidai.domain.DownloadState
import com.isem.thirtyonedaysofandroidai.domain.ModelDownloader
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

// Day 12: the screen only starts, cancels and watches the download. The work itself runs in
// WorkManager, so it goes on when the screen or the app is closed.
class ModelSetupViewModel(private val downloader: ModelDownloader) : ViewModel() {

    private val chosenWifiOnly = MutableStateFlow<Boolean?>(null)

    val uiState: StateFlow<ModelSetupUiState> =
        combine(downloader.status, chosenWifiOnly) { status, chosen ->
            ModelSetupUiState(
                modelName = downloader.spec.fileName,
                totalMb = downloader.spec.totalMb,
                state = status.state,
                wifiOnly = chosen ?: status.requestWifiOnly ?: true,
            )
        }.stateIn(
            viewModelScope,
            SharingStarted.Eagerly,
            ModelSetupUiState(modelName = downloader.spec.fileName, totalMb = downloader.spec.totalMb),
        )

    /** Starts once: a second tap while a request exists is ignored (KEEP). Also Try again after a failure. */
    fun download() = downloader.start(uiState.value.wifiOnly)

    fun cancel() = downloader.cancel()

    /** During a download the request is replaced with the new network; the .part file resumes. */
    fun onWifiOnlyChange(wifiOnly: Boolean) {
        chosenWifiOnly.value = wifiOnly
        val state = uiState.value.state
        if (state is DownloadState.Waiting || state is DownloadState.Downloading) {
            downloader.start(wifiOnly, replace = true)
        }
    }
}

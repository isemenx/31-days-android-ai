package com.isem.thirtyonedaysofandroidai.presentation.setup

import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isNull
import assertk.assertions.isTrue
import com.isem.thirtyonedaysofandroidai.domain.DownloadError
import com.isem.thirtyonedaysofandroidai.domain.DownloadState
import com.isem.thirtyonedaysofandroidai.domain.DownloadStatus
import com.isem.thirtyonedaysofandroidai.domain.ModelDownloader
import com.isem.thirtyonedaysofandroidai.domain.ModelSpec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

/** A WorkManager stand-in: the test pushes statuses and reads what the ViewModel asked for. */
private class FakeDownloader : ModelDownloader {
    override val spec = ModelSpec(url = "https://example.test/m", sha256 = "ab", sizeBytes = 2_588_147_712L, fileName = "gemma.litertlm")
    override val status = MutableSharedFlow<DownloadStatus>(replay = 1)
    val starts = mutableListOf<Pair<Boolean, Boolean>>()
    var cancels = 0

    override fun start(wifiOnly: Boolean, replace: Boolean) {
        starts += wifiOnly to replace
    }

    override fun cancel() {
        cancels++
    }

    fun emit(state: DownloadState, requestWifiOnly: Boolean? = null) {
        status.tryEmit(DownloadStatus(state, requestWifiOnly))
    }
}

class ModelSetupViewModelTest {

    private val downloader = FakeDownloader()

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @AfterEach
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `before WorkManager answers there is no state, only the model's name and size`() {
        val vm = ModelSetupViewModel(downloader)
        assertThat(vm.uiState.value.state).isNull()
        assertThat(vm.uiState.value.modelName).isEqualTo("gemma.litertlm")
        assertThat(vm.uiState.value.totalMb).isEqualTo(2_588L)
        assertThat(vm.uiState.value.showsWifiSwitch).isFalse()
    }

    @Test
    fun `the screen follows every state the downloader reports`() {
        val vm = ModelSetupViewModel(downloader)
        listOf(
            DownloadState.NotDownloaded,
            DownloadState.Waiting(wifiOnly = true, attempt = 0),
            DownloadState.Downloading(312, 2_588),
            DownloadState.Checking,
            DownloadState.Ready,
            DownloadState.Failed(DownloadError.Damaged),
        ).forEach { state ->
            downloader.emit(state)
            assertThat(vm.uiState.value.state).isEqualTo(state)
        }
    }

    @Test
    fun `Wi-Fi only is on by default`() {
        downloader.emit(DownloadState.NotDownloaded)
        val vm = ModelSetupViewModel(downloader)
        assertThat(vm.uiState.value.wifiOnly).isTrue()
    }

    @Test
    fun `the switch shows the network the running request asked for`() {
        downloader.emit(DownloadState.Downloading(100, 2_588), requestWifiOnly = false)
        val vm = ModelSetupViewModel(downloader)
        assertThat(vm.uiState.value.wifiOnly).isFalse()
    }

    @Test
    fun `download starts with the switch's value and keeps an existing request`() {
        downloader.emit(DownloadState.NotDownloaded)
        val vm = ModelSetupViewModel(downloader)
        vm.onWifiOnlyChange(false)
        vm.download()
        assertThat(downloader.starts).containsExactly(false to false)
    }

    @Test
    fun `changing the switch before downloading only changes the switch`() {
        downloader.emit(DownloadState.NotDownloaded)
        val vm = ModelSetupViewModel(downloader)
        vm.onWifiOnlyChange(false)
        assertThat(vm.uiState.value.wifiOnly).isFalse()
        assertThat(downloader.starts).isEmpty()
    }

    @Test
    fun `changing the switch while downloading replaces the request`() {
        downloader.emit(DownloadState.Downloading(1_035, 2_588), requestWifiOnly = true)
        val vm = ModelSetupViewModel(downloader)
        vm.onWifiOnlyChange(false)
        assertThat(downloader.starts).containsExactly(false to true)
    }

    @Test
    fun `changing the switch while waiting replaces the request`() {
        downloader.emit(DownloadState.Waiting(wifiOnly = true, attempt = 0), requestWifiOnly = true)
        val vm = ModelSetupViewModel(downloader)
        vm.onWifiOnlyChange(false)
        assertThat(downloader.starts).containsExactly(false to true)
    }

    @Test
    fun `changing the switch while checking leaves the request alone`() {
        downloader.emit(DownloadState.Checking, requestWifiOnly = true)
        val vm = ModelSetupViewModel(downloader)
        vm.onWifiOnlyChange(false)
        assertThat(downloader.starts).isEmpty()
    }

    @Test
    fun `the user's choice wins over the request's tag until the request catches up`() {
        downloader.emit(DownloadState.Downloading(1_035, 2_588), requestWifiOnly = true)
        val vm = ModelSetupViewModel(downloader)
        vm.onWifiOnlyChange(false)
        downloader.emit(DownloadState.Downloading(1_040, 2_588), requestWifiOnly = true)
        assertThat(vm.uiState.value.wifiOnly).isFalse()
    }

    @Test
    fun `try again after a failure starts a new request`() {
        downloader.emit(DownloadState.Failed(DownloadError.Network("timeout")), requestWifiOnly = true)
        val vm = ModelSetupViewModel(downloader)
        vm.download()
        assertThat(downloader.starts).containsExactly(true to false)
    }

    @Test
    fun `cancel cancels the unique work`() {
        downloader.emit(DownloadState.Downloading(312, 2_588))
        val vm = ModelSetupViewModel(downloader)
        vm.cancel()
        assertThat(downloader.cancels).isEqualTo(1)
    }

    @Test
    fun `the Wi-Fi switch shows where the network still matters`() {
        val vm = ModelSetupViewModel(downloader)
        mapOf(
            DownloadState.NotDownloaded to true,
            DownloadState.Waiting(true, 0) to true,
            DownloadState.Downloading(1, 2_588) to true,
            DownloadState.Failed(DownloadError.Damaged) to true,
            DownloadState.Checking to false,
            DownloadState.Ready to false,
        ).forEach { (state, shows) ->
            downloader.emit(state)
            assertThat(vm.uiState.value.showsWifiSwitch).isEqualTo(shows)
        }
    }
}

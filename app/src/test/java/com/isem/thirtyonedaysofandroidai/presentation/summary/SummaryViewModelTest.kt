package com.isem.thirtyonedaysofandroidai.presentation.summary

import androidx.lifecycle.ViewModelStore
import assertk.assertThat
import assertk.assertions.contains
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isNull
import assertk.assertions.isTrue
import com.isem.thirtyonedaysofandroidai.domain.AiError
import com.isem.thirtyonedaysofandroidai.domain.AiException
import com.isem.thirtyonedaysofandroidai.domain.BlockReason
import com.isem.thirtyonedaysofandroidai.domain.CloudReason
import com.isem.thirtyonedaysofandroidai.domain.CloudSummarizer
import com.isem.thirtyonedaysofandroidai.domain.FakeCloud
import com.isem.thirtyonedaysofandroidai.domain.FakeConnectivity
import com.isem.thirtyonedaysofandroidai.domain.FakeNano
import com.isem.thirtyonedaysofandroidai.domain.NanoErrorCode
import com.isem.thirtyonedaysofandroidai.domain.OnDeviceException
import com.isem.thirtyonedaysofandroidai.domain.SummarySource
import com.isem.thirtyonedaysofandroidai.domain.article
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import kotlin.random.Random

class SummaryViewModelTest {

    private val main = UnconfinedTestDispatcher()
    // Stands in for Dispatchers.IO: ensureReady doesn't run until the test lets it.
    private val background = StandardTestDispatcher(main.scheduler)

    private val nano = FakeNano()
    private val cloud = FakeCloud()
    private val network = FakeConnectivity()
    private var time = 0L
    private val logs = mutableListOf<String>()

    private fun viewModel(cloud: CloudSummarizer = this.cloud) = SummaryViewModel(
        nano = nano,
        cloud = cloud,
        connectivity = network,
        background = background,
        now = { time },
        log = { logs += it },
        random = Random(1),
    )

    /** A view model whose ensureReady has answered [ready]. */
    private fun readyViewModel(ready: Boolean, cloud: CloudSummarizer = this.cloud): SummaryViewModel {
        nano.ready = { ready }
        return viewModel(cloud).also { background.scheduler.runCurrent() }
    }

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(main)
    }

    @AfterEach
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `checks Nano once on the background dispatcher and shows the download`() {
        val download = CompletableDeferred<Boolean>()
        var checks = 0
        nano.ready = { onProgress -> checks++; onProgress(0.42f); download.await() }
        val viewModel = viewModel()
        assertThat(viewModel.uiState.value.nano).isEqualTo(NanoState.Checking)
        assertThat(checks).isEqualTo(0)

        background.scheduler.runCurrent()
        assertThat(viewModel.uiState.value.nano).isEqualTo(NanoState.Downloading(0.42f))

        download.complete(true)
        background.scheduler.runCurrent()
        assertThat(viewModel.uiState.value.nano).isEqualTo(NanoState.Ready)
        assertThat(checks).isEqualTo(1)
    }

    @Test
    fun `a phone without Nano shows Unavailable`() {
        val viewModel = readyViewModel(ready = false)
        assertThat(viewModel.uiState.value.nano).isEqualTo(NanoState.Unavailable)
    }

    @Test
    fun `a failing check counts as no Nano and is logged, not thrown`() {
        nano.ready = { throw IllegalStateException("606 FEATURE_NOT_FOUND") }
        val viewModel = viewModel()
        background.scheduler.runCurrent()
        assertThat(viewModel.uiState.value.nano).isEqualTo(NanoState.Unavailable)
        assertThat(logs.single()).contains("606")
    }

    @Test
    fun `Summarise does nothing while Nano is still being checked`() {
        val viewModel = viewModel()
        viewModel.summarise(article)
        assertThat(viewModel.uiState.value.running).isFalse()
        assertThat(nano.calls + cloud.calls).isEqualTo(0)
    }

    @Test
    fun `the cloud switch is on by default and saved in the view model`() {
        val viewModel = readyViewModel(ready = true)
        assertThat(viewModel.uiState.value.cloudAllowed).isTrue()
        viewModel.setCloudAllowed(false)
        assertThat(viewModel.uiState.value.cloudAllowed).isFalse()
    }

    @Test
    fun `too short is blocked without calling anything`() {
        val viewModel = readyViewModel(ready = true)
        viewModel.summarise("Too short")
        assertThat(viewModel.uiState.value.blocked).isEqualTo(BlockReason.TooShort)
        assertThat(nano.calls + cloud.calls).isEqualTo(0)
    }

    @Test
    fun `with Nano ready the summary streams from the phone`() {
        val viewModel = readyViewModel(ready = true)
        viewModel.summarise(article)
        val state = viewModel.uiState.value
        assertThat(state.source).isEqualTo(SummarySource.OnDevice)
        assertThat(state.answer).isEqualTo("* One\n* Two")
        assertThat(state.running).isFalse()
        assertThat(cloud.calls).isEqualTo(0)
    }

    @Test
    fun `without Nano the cloud answers and says why`() {
        val viewModel = readyViewModel(ready = false)
        viewModel.summarise(article)
        val state = viewModel.uiState.value
        assertThat(state.source).isEqualTo(SummarySource.Cloud(CloudReason.NoNano))
        assertThat(state.answer).isEqualTo("* Cloud one\n* Cloud two")
        assertThat(nano.calls).isEqualTo(0)
    }

    @Test
    fun `without Nano and with the cloud off the reason shows and nothing is called`() {
        val viewModel = readyViewModel(ready = false)
        viewModel.setCloudAllowed(false)
        viewModel.summarise(article)
        assertThat(viewModel.uiState.value.blocked).isEqualTo(BlockReason.CloudOff(CloudReason.NoNano))
        assertThat(nano.calls + cloud.calls).isEqualTo(0)
    }

    @Test
    fun `a busy Nano clears its half-written text and the cloud takes over`() {
        nano.failWith = OnDeviceException(NanoErrorCode.BUSY)
        val viewModel = readyViewModel(ready = true)
        viewModel.summarise(article)
        val state = viewModel.uiState.value
        assertThat(state.source).isEqualTo(SummarySource.Cloud(CloudReason.NanoBusy))
        assertThat(state.answer).isEqualTo("* Cloud one\n* Cloud two")
        assertThat(state.error).isNull()
    }

    @Test
    fun `a Nano failure with the cloud off is a friendly error with the code`() {
        nano.failWith = OnDeviceException(NanoErrorCode.REQUEST_TOO_LARGE)
        val viewModel = readyViewModel(ready = true)
        viewModel.setCloudAllowed(false)
        viewModel.summarise(article)
        assertThat(viewModel.uiState.value.error).isEqualTo(SummaryError.OnDevice(NanoErrorCode.REQUEST_TOO_LARGE))
        assertThat(viewModel.uiState.value.running).isFalse()
        assertThat(cloud.calls).isEqualTo(0)
    }

    @Test
    fun `BACKGROUND_USE_BLOCKED asks to try again and never uses the cloud`() {
        nano.failWith = OnDeviceException(NanoErrorCode.BACKGROUND_USE_BLOCKED)
        val viewModel = readyViewModel(ready = true)
        viewModel.summarise(article)
        assertThat(viewModel.uiState.value.error).isEqualTo(SummaryError.Paused)
        assertThat(cloud.calls).isEqualTo(0)
    }

    @Test
    fun `the cloud route fails at once when offline`() {
        val viewModel = readyViewModel(ready = false)
        network.online = false
        viewModel.summarise(article)
        assertThat(viewModel.uiState.value.error).isEqualTo(SummaryError.Ai(AiError.OFFLINE))
        assertThat(viewModel.uiState.value.running).isFalse()
        assertThat(cloud.calls).isEqualTo(0)
    }

    @Test
    fun `the fallback after a Nano failure also fails at once when offline, without running Nano again`() {
        nano.failWith = OnDeviceException(NanoErrorCode.BUSY)
        val viewModel = readyViewModel(ready = true)
        network.online = false
        viewModel.summarise(article)
        val state = viewModel.uiState.value
        assertThat(state.error).isEqualTo(SummaryError.Ai(AiError.OFFLINE))
        assertThat(state.running).isFalse()
        assertThat(state.retrying).isNull()
        assertThat(nano.calls).isEqualTo(1)
        assertThat(cloud.calls).isEqualTo(0)
    }

    @Test
    fun `a busy cloud after a fallback retries only the cloud, not Nano`() {
        nano.failWith = OnDeviceException(NanoErrorCode.BUSY)
        cloud.failWith = AiException(AiError.SERVER_BUSY)
        val viewModel = readyViewModel(ready = true)
        viewModel.summarise(article)
        main.scheduler.advanceUntilIdle()
        assertThat(nano.calls).isEqualTo(1)
        assertThat(cloud.calls).isEqualTo(3)
        assertThat(viewModel.uiState.value.error).isEqualTo(SummaryError.Ai(AiError.SERVER_BUSY))
    }

    @Test
    fun `turning the cloud off while Nano works keeps the text on the phone`() {
        val release = CompletableDeferred<Unit>()
        nano.hold = release
        nano.failWith = OnDeviceException(NanoErrorCode.BUSY)
        val viewModel = readyViewModel(ready = true)
        viewModel.summarise(article)
        viewModel.setCloudAllowed(false)
        release.complete(Unit)
        assertThat(viewModel.uiState.value.error).isEqualTo(SummaryError.OnDevice(NanoErrorCode.BUSY))
        assertThat(cloud.calls).isEqualTo(0)
    }

    @Test
    fun `turning the cloud off while a cloud retry waits stops the retries`() {
        cloud.failWith = AiException(AiError.SERVER_BUSY)
        val viewModel = readyViewModel(ready = false)
        viewModel.summarise(article)
        assertThat(cloud.calls).isEqualTo(1)
        viewModel.setCloudAllowed(false)
        main.scheduler.advanceUntilIdle()
        assertThat(cloud.calls).isEqualTo(1)
        assertThat(viewModel.uiState.value.running).isFalse()
        assertThat(viewModel.uiState.value.blocked).isEqualTo(BlockReason.CloudOff(CloudReason.NoNano))
    }

    @Test
    fun `a busy cloud is retried, then shown as an error`() {
        cloud.failWith = AiException(AiError.SERVER_BUSY)
        val viewModel = readyViewModel(ready = false)
        viewModel.summarise(article)
        assertThat(viewModel.uiState.value.retrying).isEqualTo(AiError.SERVER_BUSY)

        main.scheduler.advanceUntilIdle()
        assertThat(cloud.calls).isEqualTo(3)
        assertThat(viewModel.uiState.value.error).isEqualTo(SummaryError.Ai(AiError.SERVER_BUSY))
        assertThat(viewModel.uiState.value.retrying).isNull()
    }

    @Test
    fun `an unexpected failure is a friendly error, not a crash`() {
        cloud.failWith = IllegalStateException("bug")
        val viewModel = readyViewModel(ready = false)
        viewModel.summarise(article)
        assertThat(viewModel.uiState.value.error).isEqualTo(SummaryError.Ai(AiError.UNKNOWN))
    }

    @Test
    fun `first words and done are measured from the tap`() {
        time = 1_000
        val timed = CloudSummarizer {
            flow {
                time += 400
                emit("* First\n")
                time += 900
                emit("* Second")
            }
        }
        val viewModel = readyViewModel(ready = false, cloud = timed)
        viewModel.summarise(article)
        assertThat(viewModel.uiState.value.firstWordsMs).isEqualTo(400L)
        assertThat(viewModel.uiState.value.doneMs).isEqualTo(1_300L)
    }

    @Test
    fun `Cancel stops the stream and keeps the text so far`() {
        nano.hold = CompletableDeferred()
        val viewModel = readyViewModel(ready = true)
        viewModel.summarise(article)
        assertThat(viewModel.uiState.value.running).isTrue()
        assertThat(viewModel.uiState.value.answer).isEqualTo("* One\n")

        viewModel.cancel()
        val state = viewModel.uiState.value
        assertThat(state.running).isFalse()
        assertThat(state.cancelled).isTrue()
        assertThat(state.answer).isEqualTo("* One\n")
        assertThat(state.doneMs).isNull()
    }

    @Test
    fun `Retry runs the last text again`() {
        network.online = false
        val viewModel = readyViewModel(ready = false)
        viewModel.summarise(article)
        network.online = true
        viewModel.retry()
        assertThat(viewModel.uiState.value.error).isNull()
        assertThat(viewModel.uiState.value.answer).isEqualTo("* Cloud one\n* Cloud two")
    }

    @Test
    fun `a new summary clears the last one`() {
        val viewModel = readyViewModel(ready = false)
        viewModel.summarise("Too short")
        viewModel.summarise(article)
        assertThat(viewModel.uiState.value.blocked).isNull()
        assertThat(viewModel.uiState.value.answer).isEqualTo("* Cloud one\n* Cloud two")
    }

    @Test
    fun `clearing the view model closes the Nano client`() {
        val viewModel = readyViewModel(ready = true)
        ViewModelStore().apply { put("summary", viewModel) }.clear()
        assertThat(nano.closed).isTrue()
    }
}

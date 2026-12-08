package com.isem.thirtyonedaysofandroidai.presentation.device

import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isNull
import assertk.assertions.isTrue
import com.isem.thirtyonedaysofandroidai.domain.DeviceFacts
import com.isem.thirtyonedaysofandroidai.domain.DeviceInfo
import com.isem.thirtyonedaysofandroidai.domain.Fit
import com.isem.thirtyonedaysofandroidai.domain.NanoChecker
import com.isem.thirtyonedaysofandroidai.domain.NanoStatus
import com.isem.thirtyonedaysofandroidai.domain.catalogue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

class DeviceViewModelTest {

    private val main = UnconfinedTestDispatcher()
    // A separate dispatcher stands in for Dispatchers.IO: nothing runs on it until the test lets it.
    private val background = StandardTestDispatcher(main.scheduler)

    private val pixel = DeviceFacts("Google Pixel 8 Pro", "Google Tensor G3", 36, 11.5, 4.0, 100.0, false)
    private val small = DeviceFacts("Small phone", "Unknown", 34, 3.7, 1.2, 40.0, false)

    private var reads = 0
    private var checks = 0
    private val nanoAnswer = CompletableDeferred<NanoStatus>()

    private fun viewModel(facts: DeviceFacts = pixel) = DeviceViewModel(
        deviceInfo = DeviceInfo { reads++; facts },
        nanoChecker = NanoChecker { checks++; nanoAnswer.await() },
        background = background,
    )

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(main)
    }

    @AfterEach
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `reads the facts and asks AICore on the background dispatcher`() {
        val viewModel = viewModel()
        assertThat(viewModel.uiState.value.facts).isNull()
        assertThat(reads).isEqualTo(0)

        background.scheduler.runCurrent()

        assertThat(viewModel.uiState.value.facts).isEqualTo(pixel)
        assertThat(reads).isEqualTo(1)
        assertThat(checks).isEqualTo(1)
    }

    @Test
    fun `shows the facts and the models while AICore is still answering`() {
        val viewModel = viewModel()
        background.scheduler.runCurrent()

        val state = viewModel.uiState.value
        assertThat(state.nano).isNull()
        assertThat(state.rows.map { it.fit }).isEqualTo(listOf(Fit.FITS, Fit.FITS, Fit.FITS, Fit.TIGHT))
        assertThat(state.rows.map { it.model }).isEqualTo(catalogue)
        assertThat(state.canShare).isFalse()
    }

    @Test
    fun `the Nano answer completes the state and allows sharing`() {
        val viewModel = viewModel()
        background.scheduler.runCurrent()

        nanoAnswer.complete(NanoStatus.AVAILABLE)
        background.scheduler.advanceUntilIdle()

        assertThat(viewModel.uiState.value.nano).isEqualTo(NanoStatus.AVAILABLE)
        assertThat(viewModel.uiState.value.canShare).isTrue()
        assertThat(checks).isEqualTo(1)
    }

    @Test
    fun `the card names the biggest model that fits`() {
        val viewModel = viewModel()
        background.scheduler.runCurrent()

        assertThat(viewModel.uiState.value.biggestFit?.name).isEqualTo("Gemma 4 E2B")
        assertThat(viewModel.uiState.value.biggestTight?.name).isEqualTo("Gemma 4 E4B")
    }

    @Test
    fun `when nothing but the smallest fits, the biggest tight model is there for the card`() {
        val viewModel = viewModel(small)
        background.scheduler.runCurrent()

        assertThat(viewModel.uiState.value.biggestFit?.name).isEqualTo("FunctionGemma 270M")
        assertThat(viewModel.uiState.value.biggestTight?.name).isEqualTo("Gemma 3 1B")
    }
}

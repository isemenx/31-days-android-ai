package com.isem.thirtyonedaysofandroidai.presentation.harness

import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isNull
import assertk.assertions.isTrue
import assertk.assertions.startsWith
import com.isem.thirtyonedaysofandroidai.domain.FakeEngine
import com.isem.thirtyonedaysofandroidai.domain.ModelFile
import com.isem.thirtyonedaysofandroidai.domain.ModelSlot
import com.isem.thirtyonedaysofandroidai.domain.Where
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import java.io.File

class HarnessViewModelTest {

    private val main = UnconfinedTestDispatcher()
    private val model = ModelFile(File("/m/gemma-4-E2B-it.litertlm"), 2_588_147_712)
    private var files = listOf(model)
    private val slot = ModelSlot()
    private val devices = mutableListOf<FakeEngine>()
    private val clouds = mutableListOf<FakeEngine>()
    private val logs = mutableListOf<String>()
    private var configureDevice: (FakeEngine) -> Unit = {}

    @BeforeEach
    fun setUp() = Dispatchers.setMain(main)

    @AfterEach
    fun tearDown() = Dispatchers.resetMain()

    private fun viewModel() = HarnessViewModel(
        findModels = { files },
        newDeviceEngine = { file -> FakeEngine("Device · ${file.name} (GPU)", Where.DEVICE).also { configureDevice(it); devices += it } },
        newCloudEngine = { FakeEngine("Cloud · m").also { clouds += it } },
        cloudName = "m",
        background = main,
        now = { 0L },
        thermal = { 0 },
        slot = slot,
        log = { logs += it },
    )

    @Test
    fun `offers one device engine per model file plus the cloud, all ticked, five runs per task`() {
        val state = viewModel().uiState.value

        assertThat(state.options.map { it.label }).containsExactly("Device · gemma-4-E2B-it", "Cloud · m")
        assertThat(state.options.all { it.checked }).isTrue()
        assertThat(state.runsPerTask).isEqualTo(5)
        assertThat(state.canRun).isTrue()
    }

    @Test
    fun `with no model on the phone only the cloud is offered`() {
        files = emptyList()

        assertThat(viewModel().uiState.value.options.map { it.where }).containsExactly(Where.CLOUD)
    }

    @Test
    fun `a model folder that can't be read leaves only the cloud and logs why`() {
        val vm = HarnessViewModel(
            findModels = { error("no folder") }, newDeviceEngine = { error("unused") }, newCloudEngine = { FakeEngine("Cloud · m") },
            cloudName = "m", background = main, now = { 0L }, thermal = { 0 }, log = { logs += it },
        )

        assertThat(vm.uiState.value.options.map { it.where }).containsExactly(Where.CLOUD)
        assertThat(logs.single()).startsWith("Reading the folder failed")
    }

    @Test
    fun `runs per task stay between 3 and 10`() {
        val vm = viewModel()

        vm.setRuns(2)
        assertThat(vm.uiState.value.runsPerTask).isEqualTo(MIN_RUNS)
        vm.setRuns(11)
        assertThat(vm.uiState.value.runsPerTask).isEqualTo(MAX_RUNS)
        vm.setRuns(7)
        assertThat(vm.uiState.value.runsPerTask).isEqualTo(7)
    }

    @Test
    fun `an unticked engine doesn't run, and nothing ticked can't run, and a refresh keeps the ticks`() {
        val vm = viewModel()
        val (device, cloud) = vm.uiState.value.options

        vm.toggle(device)
        vm.refresh()
        assertThat(vm.uiState.value.options.map { it.checked }).containsExactly(false, true)
        vm.toggle(cloud)
        assertThat(vm.uiState.value.canRun).isFalse()
        vm.runHarness()
        assertThat(clouds).isEqualTo(emptyList<FakeEngine>())
    }

    @Test
    fun `a run gives a report per engine, a table per task and the CSV, with the chosen runs`() {
        val vm = viewModel()
        vm.setRuns(3)

        vm.runHarness()

        val state = vm.uiState.value
        assertThat(state.isRunning).isFalse()
        assertThat(state.reports.map { it.engine }).containsExactly("Device · gemma-4-E2B-it (GPU)", "Cloud · m")
        assertThat(state.reports.map { it.runs.size }).containsExactly(9, 9)
        assertThat(state.tables.map { it.task }).containsExactly("short", "summary", "json")
        assertThat(state.tables.first().rows.size).isEqualTo(2)
        assertThat(state.csv.lines().size).isEqualTo(19)
        assertThat(devices.single().closed && clouds.single().closed).isTrue()
        assertThat(logs.last()).startsWith("CSV")
    }

    @Test
    fun `running a phone model makes the loaded chat let its model go first`() = runTest {
        var chatReleased = false
        slot.take("chat") { chatReleased = true }

        viewModel().runHarness()

        assertThat(chatReleased).isTrue()
    }

    @Test
    fun `a cloud-only run leaves the chat's model loaded`() = runTest {
        var chatReleased = false
        slot.take("chat") { chatReleased = true }
        val vm = viewModel()
        vm.toggle(vm.uiState.value.options.first())

        vm.runHarness()

        assertThat(chatReleased).isFalse()
    }

    @Test
    fun `while running the step shows, ticks and runs can't change, and Stop closes the engine and keeps what finished`() {
        configureDevice = { it.reply = { flow { awaitCancellation() } } }
        val vm = viewModel()
        // The phone's model runs first and hangs on its first reply.
        val device = vm.uiState.value.options.first()

        vm.runHarness()
        val running = vm.uiState.value
        assertThat(running.progress).isEqualTo("Device · gemma-4-E2B-it (GPU) · short · warm-up")
        vm.toggle(device)
        vm.setRuns(9)
        assertThat(vm.uiState.value.options.first().checked).isTrue()
        assertThat(vm.uiState.value.runsPerTask).isEqualTo(5)

        vm.stop()

        val stopped = vm.uiState.value
        assertThat(stopped.isRunning).isFalse()
        assertThat(stopped.stopped).isTrue()
        assertThat(stopped.reports.size).isEqualTo(0)
        assertThat(devices.single().closed).isTrue()
        // The cloud never started: engines run in the order shown.
        assertThat(clouds.single().prepares).isEqualTo(0)
    }

    @Test
    fun `a new run clears the stopped note and the old reports`() {
        configureDevice = { it.reply = { flow { awaitCancellation() } } }
        val vm = viewModel()
        vm.runHarness()
        vm.stop()
        configureDevice = {}
        vm.toggle(vm.uiState.value.options.first())

        vm.runHarness()

        assertThat(vm.uiState.value.stopped).isFalse()
        assertThat(vm.uiState.value.reports.map { it.engine }).containsExactly("Cloud · m")
        assertThat(vm.uiState.value.progress).isNull()
    }
}

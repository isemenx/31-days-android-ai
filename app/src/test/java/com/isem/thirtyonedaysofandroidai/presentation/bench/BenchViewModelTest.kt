package com.isem.thirtyonedaysofandroidai.presentation.bench

import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isInstanceOf
import assertk.assertions.isNull
import assertk.assertions.isTrue
import assertk.assertions.prop
import com.isem.thirtyonedaysofandroidai.domain.BenchStep
import com.isem.thirtyonedaysofandroidai.domain.FakeLlm
import com.isem.thirtyonedaysofandroidai.domain.ModelFile
import com.isem.thirtyonedaysofandroidai.domain.ModelSlot
import com.isem.thirtyonedaysofandroidai.domain.OnDeviceLlm
import com.isem.thirtyonedaysofandroidai.domain.PROBES
import com.isem.thirtyonedaysofandroidai.domain.SizeTradeOff
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import java.io.File
import java.io.FileNotFoundException

class BenchViewModelTest {

    private val main = UnconfinedTestDispatcher()
    private val small = ModelFile(File("/m/gemma3-1b-it-int4.litertlm"), 584_000_000)
    private val big = ModelFile(File("/m/gemma.litertlm"), 2_588_000_000)
    private var files = listOf(small, big)
    private var findModels: () -> List<ModelFile> = { files }
    private val llms = mutableListOf<FakeLlm>()
    private val logs = mutableListOf<String>()
    private var memory = 0
    private val slot = ModelSlot()

    /** Every engine answers every probe right, so a model passes them all unless the test says otherwise. */
    private var configure: (FakeLlm, Int) -> Unit = { _, _ -> }

    @BeforeEach
    fun setUp() = Dispatchers.setMain(main)

    @AfterEach
    fun tearDown() = Dispatchers.resetMain()

    private fun allRight() = { q: String ->
        flowOf(PROBES.firstOrNull { it.question == q }?.mustContain?.joinToString(" ") ?: "x".repeat(40))
    }

    private fun newLlm(): OnDeviceLlm = FakeLlm().also { llm ->
        llm.reply = allRight()
        configure(llm, llms.size)
        llms += llm
    }

    private fun viewModel(newLlm: () -> OnDeviceLlm = ::newLlm) = BenchViewModel(
        folder = "/m", findModels = { findModels() }, newLlm = newLlm,
        memoryMb = { memory.also { memory += 100 } }, background = main, now = { 0L }, slot = slot,
        log = { logs += it },
    )

    @Test
    fun `lists the files found, all checked, and asks for adb push only when there are fewer than two`() {
        val vm = viewModel()
        assertThat(vm.uiState.value.files.map { it.model }).containsExactly(small, big)
        assertThat(vm.uiState.value.files.all { it.checked }).isTrue()
        assertThat(vm.uiState.value.needsMoreFiles).isFalse()

        files = listOf(small)
        vm.refresh()
        assertThat(vm.uiState.value.needsMoreFiles).isTrue()
        assertThat(vm.uiState.value.canRun).isTrue()
    }

    @Test
    fun `an unchecked file stays unchecked after Check again`() {
        val vm = viewModel()
        vm.toggle(big)
        vm.refresh()
        assertThat(vm.uiState.value.files.map { it.checked }).containsExactly(true, false)
    }

    @Test
    fun `nothing checked, nothing to run`() {
        val vm = viewModel()
        vm.toggle(small)
        vm.toggle(big)
        assertThat(vm.uiState.value.canRun).isFalse()
        vm.runBench()
        assertThat(llms.size).isEqualTo(0)
    }

    @Test
    fun `runs the checked models one after another, each in its own engine that is closed before the next loads`() {
        val vm = viewModel()
        val openAtLoad = mutableListOf<Int>()
        configure = { llm, _ ->
            val previous = llms.toList()
            llm.loadError = null
            llm.reply = allRight()
            // Records how many earlier engines are still open when this one is created.
            openAtLoad += previous.count { !it.closed }
        }

        vm.runBench()

        val state = vm.uiState.value
        assertThat(llms.size).isEqualTo(2)
        assertThat(openAtLoad).containsExactly(0, 0)
        assertThat(llms.all { it.closed }).isTrue()
        assertThat(state.columns.map { it.name }).containsExactly("gemma3-1b-it-int4", "gemma")
        assertThat(state.isRunning).isFalse()
        val first = (state.columns.first() as BenchColumn.Done).bench
        assertThat(first.passed).isEqualTo(PROBES.size)
        assertThat(first.ramMb).isEqualTo(100)
        assertThat(state.tradeOff).isEqualTo(SizeTradeOff("gemma3-1b-it-int4", PROBES.size, PROBES.size, 23))
    }

    @Test
    fun `only the checked models run`() {
        val vm = viewModel()
        vm.toggle(small)
        vm.runBench()
        assertThat(vm.uiState.value.columns.map { it.name }).containsExactly("gemma")
    }

    @Test
    fun `shows which model and which probe is running, and the button is off meanwhile`() {
        val gate = CompletableDeferred<Unit>()
        val vm = viewModel(newLlm = {
            FakeLlm().apply {
                reply = { text ->
                    kotlinx.coroutines.flow.flow {
                        if (text == PROBES[2].question) gate.await()
                        emit("x")
                    }
                }
            }
        })

        vm.runBench()

        val state = vm.uiState.value
        assertThat(state.progress).isEqualTo(BenchProgress("gemma3-1b-it-int4", BenchStep.Probing(3, PROBES.size)))
        assertThat(state.canRun).isFalse()
        vm.toggle(small)
        assertThat(vm.uiState.value.files.first().checked).isTrue()
        gate.complete(Unit)
    }

    @Test
    fun `a model that runs out of memory gets its column and the next one still runs`() {
        configure = { llm, index -> if (index == 1) llm.loadError = OutOfMemoryError() }
        files = listOf(small, big, ModelFile(File("/m/qwen.litertlm"), 1_600_000_000))
        val vm = viewModel()

        vm.runBench()

        val columns = vm.uiState.value.columns
        assertThat(columns.size).isEqualTo(3)
        assertThat(columns[1]).isEqualTo(BenchColumn.Failed("gemma", 2_588, BenchError.OUT_OF_MEMORY))
        assertThat(columns[2]).isInstanceOf(BenchColumn.Done::class)
        assertThat(llms.all { it.closed }).isTrue()
        assertThat(logs).prop("contains OOM") { it.any { line -> line == "gemma: out of memory" } }.isTrue()
    }

    @Test
    fun `a load error and a failure after loading are told apart`() {
        configure = { llm, index ->
            if (index == 0) llm.loadError = FileNotFoundException("gone")
            if (index == 1) llm.reply = { kotlinx.coroutines.flow.flow { error("native") } }
        }
        val vm = viewModel()

        vm.runBench()

        assertThat(vm.uiState.value.columns.map { (it as BenchColumn.Failed).error })
            .containsExactly(BenchError.LOAD_FAILED, BenchError.FAILED)
        assertThat(vm.uiState.value.tradeOff).isNull()
    }

    @Test
    fun `a new run starts with an empty table`() {
        val vm = viewModel()
        vm.runBench()
        vm.toggle(small)
        vm.runBench()
        assertThat(vm.uiState.value.columns.map { it.name }).containsExactly("gemma")
    }

    @Test
    fun `failed probes are logged with what the model said`() {
        configure = { llm, index -> if (index == 0) llm.reply = { flowOf("no idea") } }
        files = listOf(small)
        val vm = viewModel()

        vm.runBench()

        assertThat(logs.count { it.startsWith("gemma3-1b-it-int4 FAILED ") }).isEqualTo(PROBES.size)
        assertThat(logs).prop("first failure") { it.first { line -> "FAILED" in line } }
            .isEqualTo("gemma3-1b-it-int4 FAILED What is the capital of Australia? One word. -> no idea")
    }

    @Test
    fun `the chat's model is released before the bench loads its first model`() {
        val order = mutableListOf<String>()
        kotlinx.coroutines.test.runTest(main) { slot.take("chat") { order += "chat released" } }
        configure = { _, index -> order += "bench loads $index" }
        val vm = viewModel()

        vm.runBench()

        assertThat(order).containsExactly("chat released", "bench loads 0", "bench loads 1")
    }

    @Test
    fun `the chat loading during a run stops the run and frees the slot`() {
        val gate = CompletableDeferred<Unit>()
        val vm = viewModel(newLlm = {
            FakeLlm().also { llm ->
                llm.reply = { kotlinx.coroutines.flow.flow { gate.await(); emit("x") } }
                llms += llm
            }
        })
        vm.runBench()
        assertThat(vm.uiState.value.isRunning).isTrue()

        val released = mutableListOf<String>()
        kotlinx.coroutines.test.runTest(main) { slot.take("chat") { released += "never" } }

        assertThat(vm.uiState.value.isRunning).isFalse()
        assertThat(llms.single().closed).isTrue()
        assertThat(vm.uiState.value.columns).isEqualTo(emptyList())
        assertThat(released).isEqualTo(emptyList())
    }

    @Test
    fun `an empty folder lists nothing, asks for adb push and has nothing to run`() {
        files = emptyList()
        val vm = viewModel()

        assertThat(vm.uiState.value.files).isEqualTo(emptyList())
        assertThat(vm.uiState.value.needsMoreFiles).isTrue()
        assertThat(vm.uiState.value.canRun).isFalse()
        vm.runBench()
        assertThat(llms).isEqualTo(emptyList())
    }

    @Test
    fun `a folder that can't be read shows no files and logs why`() {
        findModels = { throw SecurityException("no access") }
        val vm = viewModel()

        assertThat(vm.uiState.value.files).isEqualTo(emptyList())
        assertThat(vm.uiState.value.scanned).isTrue()
        assertThat(vm.uiState.value.needsMoreFiles).isTrue()
        assertThat(logs).containsExactly("Reading the folder failed: no access")
    }

    @Test
    fun `ticks and Check again are ignored while a run is going`() {
        val gate = CompletableDeferred<Unit>()
        val vm = viewModel(newLlm = {
            FakeLlm().also { llm ->
                llm.reply = { kotlinx.coroutines.flow.flow { gate.await(); emit("x") } }
                llms += llm
            }
        })
        vm.runBench()
        assertThat(vm.uiState.value.isRunning).isTrue()

        vm.toggle(big)
        files = listOf(small)
        vm.refresh()

        assertThat(vm.uiState.value.files.map { it.model }).containsExactly(small, big)
        assertThat(vm.uiState.value.files.all { it.checked }).isTrue()
        gate.complete(Unit)
    }
}

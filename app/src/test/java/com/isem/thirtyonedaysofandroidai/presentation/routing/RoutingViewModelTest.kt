package com.isem.thirtyonedaysofandroidai.presentation.routing

import assertk.assertThat
import assertk.assertions.isEmpty
import assertk.assertions.containsAll
import assertk.assertions.containsExactly
import assertk.assertions.hasSize
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isNull
import assertk.assertions.isTrue
import com.isem.thirtyonedaysofandroidai.domain.AiError
import com.isem.thirtyonedaysofandroidai.domain.AiException
import com.isem.thirtyonedaysofandroidai.domain.CloudPolicy
import com.isem.thirtyonedaysofandroidai.domain.CloudPolicyStore
import com.isem.thirtyonedaysofandroidai.domain.Conditions
import com.isem.thirtyonedaysofandroidai.domain.FakeEngine
import com.isem.thirtyonedaysofandroidai.domain.Kind
import com.isem.thirtyonedaysofandroidai.domain.ModelSlot
import com.isem.thirtyonedaysofandroidai.domain.RoutingRules
import com.isem.thirtyonedaysofandroidai.domain.EXAMPLES
import com.isem.thirtyonedaysofandroidai.domain.Where
import com.isem.thirtyonedaysofandroidai.domain.Why
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

class RoutingViewModelTest {

    private class FakePolicyStore : CloudPolicyStore {
        override val policy = MutableStateFlow(CloudPolicy.WIFI_ONLY)
        override suspend fun set(policy: CloudPolicy) {
            this.policy.value = policy
        }
    }

    private val main = UnconfinedTestDispatcher()
    private var fileExists = true
    private val modelReady = MutableStateFlow(true)
    private val devices = mutableListOf<FakeEngine>()
    private var configureDevice: (FakeEngine) -> Unit = { it.reply = { flowOf("on ", "phone") } }
    private val cloud = FakeEngine("Cloud", Where.CLOUD).apply { reply = { flowOf("in ", "cloud") } }
    private val store = FakePolicyStore()
    private val slot = ModelSlot()
    private var online = true
    private var metered = false
    private val conditionsSeen = mutableListOf<Conditions>()
    private val logs = mutableListOf<String>()

    @BeforeEach
    fun setUp() = Dispatchers.setMain(main)

    @AfterEach
    fun tearDown() = Dispatchers.resetMain()

    private fun viewModel() = RoutingViewModel(
        modelExists = { fileExists },
        modelReady = modelReady,
        newDeviceEngine = { FakeEngine("Device", Where.DEVICE).also { configureDevice(it); devices += it } },
        cloud = cloud,
        readConditions = { ready, policy ->
            Conditions(ready, online, metered, powerSave = false, thermal = 0, cloudPolicy = policy).also { conditionsSeen += it }
        },
        policyStore = store,
        rules = RoutingRules(),
        background = main,
        now = { 0L },
        slot = slot,
        log = { logs += it },
    )

    private fun RoutingViewModel.ask(kind: Kind, text: String = "hello", private: Boolean = false) {
        setKind(kind)
        setPrompt(text)
        setPrivate(private)
        send()
    }

    @Test
    fun `starts with Wi-Fi only, a short answer and nothing loaded until the tab is in front`() {
        val vm = viewModel()

        assertThat(vm.uiState.value.policy).isEqualTo(CloudPolicy.WIFI_ONLY)
        assertThat(vm.uiState.value.kind).isEqualTo(Kind.SHORT)
        assertThat(devices).hasSize(0)
    }

    @Test
    fun `the tab in front prepares the phone's model once`() {
        val vm = viewModel()

        vm.onForeground()
        vm.onForeground()

        assertThat(devices).hasSize(1)
        assertThat(devices.single().prepares).isEqualTo(1)
        assertThat(vm.uiState.value.device).isEqualTo(DeviceStatus.READY)
    }

    @Test
    fun `no model file means nothing to prepare`() {
        fileExists = false
        val vm = viewModel()

        vm.onForeground()

        assertThat(devices).hasSize(0)
        assertThat(vm.uiState.value.device).isEqualTo(DeviceStatus.NOT_DOWNLOADED)
    }

    @Test
    fun `the background closes the model and the next foreground loads it again`() {
        val vm = viewModel()
        vm.onForeground()

        vm.onBackground()

        assertThat(devices.single().closed).isTrue()
        assertThat(vm.uiState.value.device).isEqualTo(DeviceStatus.RELEASED)

        vm.onForeground()
        assertThat(devices).hasSize(2)
        assertThat(vm.uiState.value.device).isEqualTo(DeviceStatus.READY)
    }

    @Test
    fun `a short answer runs on the phone with its label and is logged`() {
        val vm = viewModel()
        vm.onForeground()

        vm.ask(Kind.SHORT)

        val state = vm.uiState.value
        assertThat(state.source).isEqualTo(SourceLabel(Where.DEVICE, Why.FASTER_HERE))
        assertThat(state.reply).isEqualTo("on phone")
        assertThat(state.isAnswering).isFalse()
        assertThat(state.decisions.single().route).isEqualTo(Where.DEVICE)
        assertThat(conditionsSeen.single().deviceReady).isTrue()
    }

    @Test
    fun `a summary goes to the cloud on Wi-Fi`() {
        val vm = viewModel()
        vm.onForeground()

        vm.ask(Kind.SUMMARY)

        assertThat(vm.uiState.value.source).isEqualTo(SourceLabel(Where.CLOUD, Why.BETTER_IN_CLOUD))
        assertThat(vm.uiState.value.reply).isEqualTo("in cloud")
    }

    @Test
    fun `Wi-Fi only on mobile data keeps a summary on the phone`() {
        metered = true
        val vm = viewModel()
        vm.onForeground()

        vm.ask(Kind.SUMMARY)

        assertThat(vm.uiState.value.source).isEqualTo(SourceLabel(Where.DEVICE, Why.MOBILE_DATA))
        assertThat(cloud.generates).isEqualTo(0)
    }

    @Test
    fun `a private request never reaches the cloud, even when the phone fails`() {
        configureDevice = { it.reply = { flow { throw IllegalStateException("GPU lost") } } }
        val vm = viewModel()
        vm.onForeground()

        vm.ask(Kind.SUMMARY, private = true)

        assertThat(cloud.generates).isEqualTo(0)
        assertThat(vm.uiState.value.source).isEqualTo(SourceLabel(Where.DEVICE, Why.PRIVATE))
        assertThat(vm.uiState.value.error).isEqualTo(AiError.UNKNOWN)
        assertThat(vm.uiState.value.decisions).hasSize(0)
    }

    @Test
    fun `a failing phone falls back to the cloud and the reply starts again`() {
        configureDevice = { it.reply = { flow { emit("half"); throw IllegalStateException("GPU lost") } } }
        val vm = viewModel()
        vm.onForeground()

        vm.ask(Kind.SHORT)

        assertThat(vm.uiState.value.reply).isEqualTo("in cloud")
        assertThat(vm.uiState.value.source).isEqualTo(SourceLabel(Where.CLOUD, Why.DEVICE_FAILED))
        assertThat(vm.uiState.value.decisions.single().fellBack).isTrue()
    }

    @Test
    fun `airplane mode answers from the phone`() {
        online = false
        val vm = viewModel()
        vm.onForeground()

        vm.ask(Kind.SUMMARY)

        assertThat(vm.uiState.value.source).isEqualTo(SourceLabel(Where.DEVICE, Why.OFFLINE))
    }

    @Test
    fun `a deleted model file closes the engine and, offline, blocks with the download reason`() {
        val vm = viewModel()
        vm.onForeground()
        fileExists = false
        online = false

        vm.ask(Kind.SHORT)

        assertThat(devices.single().closed).isTrue()
        assertThat(vm.uiState.value.blocked).isEqualTo(Why.NOT_DOWNLOADED_NO_CLOUD)
        assertThat(vm.uiState.value.device).isEqualTo(DeviceStatus.NOT_DOWNLOADED)
        assertThat(vm.uiState.value.source).isNull()
    }

    @Test
    fun `a deleted model file sends a short answer to the cloud when it is allowed`() {
        val vm = viewModel()
        vm.onForeground()
        fileExists = false

        vm.ask(Kind.SHORT)

        assertThat(vm.uiState.value.source).isEqualTo(SourceLabel(Where.CLOUD, Why.DEVICE_NOT_READY))
    }

    @Test
    fun `a cloud error with no phone to fall back to shows the error`() {
        fileExists = false
        cloud.reply = { flow { throw AiException(AiError.QUOTA) } }
        val vm = viewModel()

        vm.ask(Kind.SHORT)

        assertThat(vm.uiState.value.error).isEqualTo(AiError.QUOTA)
        assertThat(vm.uiState.value.isAnswering).isFalse()
    }

    @Test
    fun `the setting is saved through the store and used on the next Send`() {
        metered = true
        val vm = viewModel()
        vm.onForeground()

        vm.setPolicy(CloudPolicy.ALLOWED)
        vm.ask(Kind.SUMMARY)

        assertThat(store.policy.value).isEqualTo(CloudPolicy.ALLOWED)
        assertThat(vm.uiState.value.source).isEqualTo(SourceLabel(Where.CLOUD, Why.BETTER_IN_CLOUD))
    }

    @Test
    fun `Stop ends the reply and a blank prompt can't be sent`() {
        configureDevice = { it.reply = { flow { emit("so far"); awaitCancellation() } } }
        val vm = viewModel()
        vm.onForeground()
        vm.ask(Kind.SHORT)
        assertThat(vm.uiState.value.isAnswering).isTrue()

        vm.stop()

        assertThat(vm.uiState.value.isAnswering).isFalse()
        assertThat(vm.uiState.value.reply).isEqualTo("so far")
        vm.setPrompt("   ")
        assertThat(vm.uiState.value.canSend).isFalse()
    }

    @Test
    fun `leaving the screen stops a reply in progress`() {
        configureDevice = { it.reply = { flow { emit("so far"); awaitCancellation() } } }
        val vm = viewModel()
        vm.onForeground()
        vm.ask(Kind.SHORT)

        vm.onBackground()

        assertThat(vm.uiState.value.isAnswering).isFalse()
        assertThat(devices.single().closed).isTrue()
    }

    @Test
    fun `another tab taking the model slot closes the router's model, the next Send loads it again`() = runTest {
        val vm = viewModel()
        vm.onForeground()

        slot.take(owner = "chat") {}

        assertThat(devices.single().closed).isTrue()
        assertThat(vm.uiState.value.device).isEqualTo(DeviceStatus.RELEASED)

        vm.ask(Kind.SHORT)
        assertThat(devices).hasSize(2)
        assertThat(vm.uiState.value.source).isEqualTo(SourceLabel(Where.DEVICE, Why.FASTER_HERE))
    }

    @Test
    fun `opening the tab while a bench holds the slot leaves the bench running, Send takes it`() = runTest {
        var benchStopped = false
        slot.take(owner = "bench") { benchStopped = true }
        val vm = viewModel()

        vm.onForeground()
        assertThat(devices).isEmpty()
        assertThat(benchStopped).isFalse()
        assertThat(vm.uiState.value.device).isEqualTo(DeviceStatus.RELEASED)

        vm.ask(Kind.SHORT)
        assertThat(benchStopped).isTrue()
        assertThat(vm.uiState.value.source).isEqualTo(SourceLabel(Where.DEVICE, Why.FASTER_HERE))
    }

    @Test
    fun `a model that fails to load leaves the cloud to answer`() {
        configureDevice = { it.prepareError = OutOfMemoryError("no room") }
        val vm = viewModel()
        vm.onForeground()

        assertThat(vm.uiState.value.device).isEqualTo(DeviceStatus.FAILED)
        assertThat(devices.single().closed).isTrue()
    }

    @Test
    fun `after a failed load Send and coming back don't load again, a new download does`() {
        configureDevice = { it.prepareError = OutOfMemoryError("no room") }
        val vm = viewModel()
        vm.onForeground()

        vm.ask(Kind.SHORT)
        vm.onBackground()
        vm.onForeground()
        assertThat(devices).hasSize(1)
        assertThat(vm.uiState.value.source).isEqualTo(SourceLabel(Where.CLOUD, Why.DEVICE_NOT_READY))

        configureDevice = { it.reply = { flowOf("on ", "phone") } }
        modelReady.value = false
        modelReady.value = true
        assertThat(devices).hasSize(2)
        assertThat(vm.uiState.value.device).isEqualTo(DeviceStatus.READY)
    }

    @Test
    fun `the route log keeps the last 50 decisions, newest first`() {
        val vm = viewModel()
        vm.onForeground()

        repeat(51) { vm.ask(Kind.SHORT) }
        vm.ask(Kind.SUMMARY)

        assertThat(vm.uiState.value.decisions).hasSize(MAX_DECISIONS)
        assertThat(vm.uiState.value.decisions.first().kind).isEqualTo(Kind.SUMMARY)
    }

    @Test
    fun `Try an example fills in a prepared prompt for the chosen task, a new one on every tap`() {
        val vm = viewModel()
        vm.setKind(Kind.JSON)

        val seen = (1..12).map { vm.useExample(); vm.uiState.value.prompt }

        assertThat(EXAMPLES.getValue(Kind.JSON)).containsAll(*seen.toTypedArray())
        assertThat(seen.zipWithNext().none { (a, b) -> a == b }).isTrue()
        assertThat(seen.toSet()).hasSize(3)
    }

    @Test
    fun `the model becoming ready while the tab is in front prepares it`() {
        modelReady.value = false
        fileExists = false
        val vm = viewModel()
        vm.onForeground()
        assertThat(devices).hasSize(0)

        fileExists = true
        modelReady.value = true

        assertThat(devices).hasSize(1)
    }
}

package com.isem.thirtyonedaysofandroidai.presentation.yaad

import assertk.assertThat
import assertk.assertions.contains
import assertk.assertions.containsExactly
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isInstanceOf
import assertk.assertions.isNotNull
import assertk.assertions.isNull
import assertk.assertions.isTrue
import com.isem.thirtyonedaysofandroidai.domain.AiError
import com.isem.thirtyonedaysofandroidai.domain.CREATE_TASK
import com.isem.thirtyonedaysofandroidai.domain.CreateTask
import com.isem.thirtyonedaysofandroidai.domain.FakeConnectivity
import com.isem.thirtyonedaysofandroidai.domain.FakeFactStore
import com.isem.thirtyonedaysofandroidai.domain.FakeIndexScheduler
import com.isem.thirtyonedaysofandroidai.domain.FakeMeaningNoteStore
import com.isem.thirtyonedaysofandroidai.domain.FakeTaskStore
import com.isem.thirtyonedaysofandroidai.domain.FakeTextEmbedder
import com.isem.thirtyonedaysofandroidai.domain.FakeToolChatFactory
import com.isem.thirtyonedaysofandroidai.domain.StepOutcome
import com.isem.thirtyonedaysofandroidai.domain.StopReason
import com.isem.thirtyonedaysofandroidai.domain.TOO_LATE
import com.isem.thirtyonedaysofandroidai.domain.TaskStore
import com.isem.thirtyonedaysofandroidai.domain.ToolBridge
import com.isem.thirtyonedaysofandroidai.domain.ToolCall
import com.isem.thirtyonedaysofandroidai.domain.VOICE_RULES
import com.isem.thirtyonedaysofandroidai.domain.VoiceConsentStore
import com.isem.thirtyonedaysofandroidai.domain.VoiceRoute
import com.isem.thirtyonedaysofandroidai.domain.args
import com.isem.thirtyonedaysofandroidai.domain.calls
import com.isem.thirtyonedaysofandroidai.domain.reply
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import kotlinx.serialization.json.JsonObject
import java.time.LocalDateTime

@OptIn(ExperimentalCoroutinesApi::class)
class TalkViewModelTest {

    private val now = LocalDateTime.of(2026, 12, 21, 10, 0)
    private val tasks = FakeTaskStore()
    private val connectivity = FakeConnectivity()
    private val consent = FakeConsent()
    private val addTask = ToolCall(CREATE_TASK, args("title" to "Call the plumber"), id = "call-1")

    private class FakeConsent : VoiceConsentStore {
        val agreed = MutableStateFlow(setOf<VoiceRoute>())
        override fun agreed(route: VoiceRoute): Flow<Boolean> = agreed.map { route in it }
        override suspend fun agree(route: VoiceRoute) {
            agreed.value += route
        }
    }

    @BeforeEach
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterEach
    fun tearDown() = Dispatchers.resetMain()

    /** Hands the calls it is given to the phone, one by one, like the voice server's /next door. */
    private class FakeBridge(vararg val calls: ToolCall) : ToolBridge {
        val served = mutableListOf<String>()
        val results = mutableListOf<JsonObject>()
        var msLeft = 50_000L
        override suspend fun serve(channel: String, run: suspend (call: ToolCall, msLeft: Long) -> JsonObject) {
            served += channel
            calls.forEach { results += run(it, msLeft) }
            awaitCancellation()
        }
    }

    private fun viewModel(
        chats: FakeToolChatFactory,
        log: MutableList<String> = mutableListOf(),
        bridge: ToolBridge = ToolBridge { _, _ -> },
        store: TaskStore = tasks,
    ) = TalkViewModel(
        dayTools = listOf(CreateTask(store)),
        tasks = tasks,
        notes = FakeMeaningNoteStore(),
        memory = FakeFactStore(),
        chats = chats,
        connectivity = connectivity,
        consent = consent,
        embedder = FakeTextEmbedder(),
        scheduler = FakeIndexScheduler(),
        route = VoiceRoute.PHONE,
        bridge = bridge,
        now = { now },
        log = { log += it },
    )

    @Test
    fun `the notice shows until Continue, and Continue is remembered for this route only`() = runTest {
        val vm = viewModel(FakeToolChatFactory())
        assertThat(vm.uiState.value.agreed).isEqualTo<Boolean?>(false)
        vm.agree()
        assertThat(vm.uiState.value.agreed).isEqualTo<Boolean?>(true)
        assertThat(consent.agreed.value).isEqualTo(setOf(VoiceRoute.PHONE))
    }

    @Test
    fun `a phrase gets the agent's answer, with the voice rules after the agent rules`() = runTest {
        val chats = FakeToolChatFactory(reply("Your internet bill is due on Friday."))
        val vm = viewModel(chats)
        val answer = vm.reply("  When is my internet bill due?  ")
        assertThat(answer).isEqualTo(TalkAnswer.Said("Your internet bill is due on Friday."))
        val s = vm.uiState.value
        assertThat(s.heard).isEqualTo("When is my internet bill due?")
        assertThat(s.thinking).isFalse()
        assertThat(s.answer).isEqualTo(answer)
        assertThat(chats.lastRules).contains("Work towards the user's goal")
        assertThat(chats.lastRules.endsWith(VOICE_RULES)).isTrue()
        assertThat(chats.lastNow).isEqualTo(now)
    }

    @Test
    fun `a spoken request changes nothing until Allow, and the line says what was added`() = runTest {
        val vm = viewModel(FakeToolChatFactory(calls(addTask), reply("Added.")))
        val answer = backgroundScope.async(UnconfinedTestDispatcher(testScheduler)) { vm.reply("Add a task to call the plumber") }
        assertThat(vm.uiState.value.pending!!.text).isEqualTo("Add task: Call the plumber")
        assertThat(tasks.tasks.value).isEmpty()
        vm.answer(allow = true)
        assertThat(answer.await()).isEqualTo(TalkAnswer.Said("Added."))
        assertThat(tasks.tasks.value.map { it.title }).containsExactly("Call the plumber")
        val line = vm.uiState.value.happened.single()
        assertThat(line.step.outcome).isEqualTo(StepOutcome.DONE)
        assertThat(line.args).isEqualTo(addTask.args)
    }

    @Test
    fun `Don't allow adds nothing and the line says so`() = runTest {
        val vm = viewModel(FakeToolChatFactory(calls(addTask), reply("I didn't add it.")))
        val answer = backgroundScope.async(UnconfinedTestDispatcher(testScheduler)) { vm.reply("Add a task to call the plumber") }
        vm.answer(allow = false)
        assertThat(answer.await()).isEqualTo(TalkAnswer.Said("I didn't add it."))
        assertThat(tasks.tasks.value).isEmpty()
        assertThat(vm.uiState.value.happened.single().step.outcome).isEqualTo(StepOutcome.DECLINED)
    }

    @Test
    fun `going to the background ends the session and clears a waiting card`() = runTest {
        val vm = viewModel(FakeToolChatFactory(calls(addTask)))
        val answer = backgroundScope.async(UnconfinedTestDispatcher(testScheduler)) { vm.reply("Add a task to call the plumber") }
        assertThat(vm.uiState.value.pending!!.tool).isEqualTo(CREATE_TASK)
        vm.endSession()
        assertThat(answer.isCancelled).isTrue()
        val s = vm.uiState.value
        assertThat(s.pending).isNull()
        assertThat(s.thinking).isFalse()
        assertThat(tasks.tasks.value).isEmpty()
    }

    @Test
    fun `offline answers with a stop the screen can say`() = runTest {
        connectivity.online = false
        val vm = viewModel(FakeToolChatFactory())
        val answer = vm.reply("What bills do I have?")
        assertThat(answer).isInstanceOf(TalkAnswer.Stopped::class)
        assertThat((answer as TalkAnswer.Stopped).why).isEqualTo(StopReason.Unreachable(AiError.OFFLINE))
    }

    @Test
    fun `the first sound is logged and shown, and the next phrase clears it`() = runTest {
        val log = mutableListOf<String>()
        val vm = viewModel(FakeToolChatFactory(reply("One."), reply("Two.")), log)
        vm.reply("one")
        vm.onFirstSound(1_840)
        assertThat(vm.uiState.value.firstSoundMs).isEqualTo(1_840L)
        assertThat(log).contains("Talk: first sound after 1840 ms")
        assertThat(log.none { "one" in it && it.startsWith("Talk: heard") && it.endsWith("one") }).isTrue() // release logs no text
        vm.reply("two")
        assertThat(vm.uiState.value.firstSoundMs).isNull()
    }

    @Test
    fun `the cloud agent's call runs on the phone only after Allow, once per conversation`() = runTest {
        val bridge = FakeBridge(addTask, ToolCall("listTasks", emptyMap(), id = "call-2"))
        val vm = viewModel(FakeToolChatFactory(), bridge = bridge)
        vm.onChannel("android-convoai-1-abc")
        vm.onChannel("android-convoai-1-abc") // recomposition: the same conversation is served once
        assertThat(bridge.served).containsExactly("android-convoai-1-abc")
        assertThat(vm.uiState.value.pending!!.text).isEqualTo("Add task: Call the plumber")
        assertThat(tasks.tasks.value).isEmpty()
        vm.answer(allow = true)
        assertThat(tasks.tasks.value.map { it.title }).containsExactly("Call the plumber")
        assertThat(vm.uiState.value.happened.map { it.step.tool }).containsExactly(CREATE_TASK, "listTasks")
        assertThat(bridge.results[1].toString()).contains("Call the plumber")
    }

    @Test
    fun `ending the conversation stops the bridge and clears a waiting card`() = runTest {
        val bridge = FakeBridge(addTask)
        val vm = viewModel(FakeToolChatFactory(), bridge = bridge)
        vm.onChannel("android-convoai-1-abc")
        assertThat(vm.uiState.value.pending).isNotNull()
        vm.onChannel(null)
        assertThat(vm.uiState.value.pending).isNull()
        assertThat(tasks.tasks.value).isEmpty()
        assertThat(bridge.results).isEmpty()
    }

    @Test
    fun `nobody tapping in time tells the agent nothing changed`() = runTest {
        val bridge = FakeBridge(addTask).apply { msLeft = 1_000 }
        val vm = viewModel(FakeToolChatFactory(), bridge = bridge)
        vm.onChannel("android-convoai-1-abc")
        assertThat(vm.uiState.value.pending).isNotNull()
        testScheduler.advanceTimeBy(1_001)
        assertThat(vm.uiState.value.pending).isNull()
        assertThat(bridge.results.single().toString()).contains(TOO_LATE)
        assertThat(tasks.tasks.value).isEmpty()
        assertThat(vm.uiState.value.happened).isEmpty()
    }

    @Test
    fun `a write approved just before the time ran out reports what it really did`() = runTest {
        val slow = SlowTaskStore(tasks)
        val bridge = FakeBridge(addTask).apply { msLeft = 1_000 }
        val vm = viewModel(FakeToolChatFactory(), bridge = bridge, store = slow)
        vm.onChannel("android-convoai-1-abc")
        testScheduler.advanceTimeBy(900)
        vm.answer(allow = true) // the write takes 500 ms, so the time runs out in the middle of it
        testScheduler.advanceTimeBy(1_000)
        assertThat(tasks.tasks.value.map { it.title }).containsExactly("Call the plumber")
        assertThat(bridge.results.single().toString()).contains("created")
        assertThat(vm.uiState.value.happened.single().step.outcome).isEqualTo(StepOutcome.DONE)
    }

    @Test
    fun `a late write that found the task already there is not shown as a new task`() = runTest {
        tasks.add("Call the plumber", null)
        val bridge = FakeBridge(addTask).apply { msLeft = 1_000 }
        val vm = viewModel(FakeToolChatFactory(), bridge = bridge, store = SlowTaskStore(tasks))
        vm.onChannel("android-convoai-1-abc")
        testScheduler.advanceTimeBy(900)
        vm.answer(allow = true)
        testScheduler.advanceTimeBy(1_000)
        assertThat(bridge.results.single().toString()).contains("already exists")
        assertThat(vm.uiState.value.happened.single().step.status).isEqualTo("already exists")
    }

    /** A task store whose write takes half a second. */
    private class SlowTaskStore(private val real: FakeTaskStore) : TaskStore by real {
        override suspend fun add(title: String, due: String?): Boolean {
            delay(500)
            return real.add(title, due)
        }
    }
}

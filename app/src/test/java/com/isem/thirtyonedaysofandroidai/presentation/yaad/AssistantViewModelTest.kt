package com.isem.thirtyonedaysofandroidai.presentation.yaad

import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.hasSize
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isInstanceOf
import assertk.assertions.isNull
import assertk.assertions.isTrue
import com.isem.thirtyonedaysofandroidai.domain.AiError
import com.isem.thirtyonedaysofandroidai.domain.AiException
import com.isem.thirtyonedaysofandroidai.domain.CREATE_TASK
import com.isem.thirtyonedaysofandroidai.domain.CreateTask
import com.isem.thirtyonedaysofandroidai.domain.FakeConnectivity
import com.isem.thirtyonedaysofandroidai.domain.FakeIndexScheduler
import com.isem.thirtyonedaysofandroidai.domain.FakeReminders
import com.isem.thirtyonedaysofandroidai.domain.FakeTaskStore
import com.isem.thirtyonedaysofandroidai.domain.FakeTextEmbedder
import com.isem.thirtyonedaysofandroidai.domain.FakeToolChatFactory
import com.isem.thirtyonedaysofandroidai.domain.SET_REMINDER
import com.isem.thirtyonedaysofandroidai.domain.SetReminder
import com.isem.thirtyonedaysofandroidai.domain.StepOutcome
import com.isem.thirtyonedaysofandroidai.domain.ToolCall
import com.isem.thirtyonedaysofandroidai.domain.args
import com.isem.thirtyonedaysofandroidai.domain.calls
import com.isem.thirtyonedaysofandroidai.domain.reply
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import java.time.LocalDateTime

@OptIn(ExperimentalCoroutinesApi::class)
class AssistantViewModelTest {

    private val now = LocalDateTime.of(2026, 12, 19, 10, 0)
    private val tasks = FakeTaskStore()
    private val reminders = FakeReminders()
    private val connectivity = FakeConnectivity()
    private val embedder = FakeTextEmbedder()
    private val scheduler = FakeIndexScheduler()

    @BeforeEach
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterEach
    fun tearDown() = Dispatchers.resetMain()

    private fun viewModel(chats: FakeToolChatFactory) = AssistantViewModel(
        tools = listOf(CreateTask(tasks), SetReminder(reminders, now = { now })),
        chats = chats,
        connectivity = connectivity,
        embedder = embedder,
        scheduler = scheduler,
        now = { now },
    )

    private fun AssistantViewModel.say(text: String) {
        onDraft(text)
        send()
    }

    @Test
    fun `a message with no tool shows the reply under it`() = runTest {
        val vm = viewModel(FakeToolChatFactory(reply("You're welcome!")))
        vm.say("thanks!")
        val items = vm.uiState.value.items
        assertThat(items.map { it::class }).containsExactly(ChatItem.User::class, ChatItem.Reply::class)
        assertThat((items[1] as ChatItem.Reply).text).isEqualTo("You're welcome!")
        assertThat(vm.uiState.value.working).isFalse()
        assertThat(vm.uiState.value.draft).isEqualTo("")
    }

    @Test
    fun `a write tool waits on the card until Allow, then runs`() = runTest {
        val vm = viewModel(FakeToolChatFactory(calls(ToolCall(CREATE_TASK, args("title" to "Call the plumber"))), reply("Added.")))
        vm.say("Add a task to call the plumber")
        val pending = vm.uiState.value.pending
        assertThat(pending).isEqualTo(PendingApproval(CREATE_TASK, "Add task: Call the plumber"))
        assertThat(tasks.tasks.value).isEmpty()
        assertThat(vm.uiState.value.canSend).isFalse()

        vm.answer(allow = true)
        assertThat(vm.uiState.value.pending).isNull()
        assertThat(tasks.tasks.value).hasSize(1)
        val step = vm.uiState.value.items.filterIsInstance<ChatItem.Step>().single().step
        assertThat(step.status).isEqualTo("created")
        assertThat((vm.uiState.value.items.last() as ChatItem.Reply).text).isEqualTo("Added.")
    }

    @Test
    fun `Don't allow creates nothing and the line says so`() = runTest {
        val vm = viewModel(FakeToolChatFactory(calls(ToolCall(CREATE_TASK, args("title" to "Call the plumber"))), reply("Okay.")))
        vm.say("Add a task to call the plumber")
        vm.answer(allow = false)
        assertThat(tasks.tasks.value).isEmpty()
        assertThat(vm.uiState.value.items.filterIsInstance<ChatItem.Step>().single().step.outcome).isEqualTo(StepOutcome.DECLINED)
    }

    @Test
    fun `the pending card tells the screen which tool it is`() = runTest {
        val vm = viewModel(
            FakeToolChatFactory(calls(ToolCall(SET_REMINDER, args("message" to "Pay the rent", "when" to "2026-12-20T09:00"))), reply("Set."))
        )
        vm.say("Remind me to pay the rent tomorrow at 9")
        assertThat(vm.uiState.value.pending).isEqualTo(PendingApproval(SET_REMINDER, "Remind you: Pay the rent, at 2026-12-20 09:00"))
    }

    @Test
    fun `a failed request puts the message back and drops its bubble`() = runTest {
        val vm = viewModel(FakeToolChatFactory(AiException(AiError.BLOCKED)))
        vm.say("What bills do I have?")
        val state = vm.uiState.value
        assertThat(state.error).isEqualTo(AiError.BLOCKED)
        assertThat(state.draft).isEqualTo("What bills do I have?")
        assertThat(state.items).isEmpty()
        assertThat(state.working).isFalse()
    }

    @Test
    fun `offline fails at once with OFFLINE`() = runTest {
        connectivity.online = false
        val vm = viewModel(FakeToolChatFactory())
        vm.say("What bills do I have?")
        assertThat(vm.uiState.value.error).isEqualTo(AiError.OFFLINE)
    }

    @Test
    fun `a tool that ran stays on screen when the answer fails`() = runTest {
        val vm = viewModel(
            FakeToolChatFactory(calls(ToolCall(CREATE_TASK, args("title" to "Pay rent"))), AiException(AiError.BLOCKED))
        )
        vm.say("Add rent")
        vm.answer(allow = true)
        val items = vm.uiState.value.items
        assertThat(items.map { it::class }).containsExactly(ChatItem.User::class, ChatItem.Step::class)
        assertThat(vm.uiState.value.error).isEqualTo(AiError.BLOCKED)
    }

    @Test
    fun `the second request for a tool is shown as Day 20`() = runTest {
        val vm = viewModel(
            FakeToolChatFactory(
                calls(ToolCall(CREATE_TASK, args("title" to "Pay rent"))),
                calls(ToolCall(SET_REMINDER, args("message" to "Pay rent", "when" to "2026-12-20T09:00"))),
            )
        )
        vm.say("Add rent and remind me")
        vm.answer(allow = true)
        assertThat((vm.uiState.value.items.last() as ChatItem.Reply).wantsAnotherTool).isTrue()
    }

    @Test
    fun `no to notifications explains it once`() = runTest {
        val vm = viewModel(FakeToolChatFactory())
        vm.onNotificationPermission(granted = true)
        assertThat(vm.uiState.value.items).isEmpty()
        vm.onNotificationPermission(granted = false)
        vm.onNotificationPermission(granted = false)
        assertThat(vm.uiState.value.items.single()).isInstanceOf<ChatItem.NotificationsOff>()
    }

    @Test
    fun `an example chip sends at once`() = runTest {
        val chats = FakeToolChatFactory(reply("No bills found."))
        val vm = viewModel(chats)
        vm.sendExample("What bills do I have?")
        assertThat(chats.chat.messages).containsExactly("What bills do I have?")
    }

    @Test
    fun `the notes are indexed when the screen opens`() = runTest {
        viewModel(FakeToolChatFactory())
        assertThat(scheduler.runs).containsExactly(false)
    }
}

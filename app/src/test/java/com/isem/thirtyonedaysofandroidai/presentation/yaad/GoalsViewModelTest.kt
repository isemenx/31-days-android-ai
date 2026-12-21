package com.isem.thirtyonedaysofandroidai.presentation.yaad

import androidx.lifecycle.SavedStateHandle
import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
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
import com.isem.thirtyonedaysofandroidai.domain.FakeReminders
import com.isem.thirtyonedaysofandroidai.domain.FakeTaskStore
import com.isem.thirtyonedaysofandroidai.domain.FakeTextEmbedder
import com.isem.thirtyonedaysofandroidai.domain.FakeToolChatFactory
import com.isem.thirtyonedaysofandroidai.domain.MAKE_PLAN
import com.isem.thirtyonedaysofandroidai.domain.SET_REMINDER
import com.isem.thirtyonedaysofandroidai.domain.SetReminder
import com.isem.thirtyonedaysofandroidai.domain.StopReason
import com.isem.thirtyonedaysofandroidai.domain.ToolCall
import com.isem.thirtyonedaysofandroidai.domain.args
import com.isem.thirtyonedaysofandroidai.domain.calls
import com.isem.thirtyonedaysofandroidai.domain.reply
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import com.isem.thirtyonedaysofandroidai.domain.ToolDeclaration
import com.isem.thirtyonedaysofandroidai.domain.YaadTool
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.JsonPrimitive
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import java.time.LocalDateTime

@OptIn(ExperimentalCoroutinesApi::class)
class GoalsViewModelTest {

    private val now = LocalDateTime.of(2026, 12, 21, 10, 0)
    private val tasks = FakeTaskStore()
    private val reminders = FakeReminders()
    private val memory = FakeFactStore(listOf("Prefers reminders at 8 am"))
    private val connectivity = FakeConnectivity()

    @BeforeEach
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterEach
    fun tearDown() = Dispatchers.resetMain()

    private fun viewModel(chats: FakeToolChatFactory, saved: SavedStateHandle = SavedStateHandle()) = GoalsViewModel(
        savedState = saved,
        dayTools = listOf(CreateTask(tasks), SetReminder(reminders, now = { now })),
        tasks = tasks,
        notes = FakeMeaningNoteStore(),
        memory = memory,
        chats = chats,
        connectivity = connectivity,
        embedder = FakeTextEmbedder(),
        scheduler = FakeIndexScheduler(),
        now = { now },
    )

    private fun GoalsViewModel.goal(text: String) {
        onDraft(text)
        start()
    }

    private val addTask = ToolCall(CREATE_TASK, args("title" to "Pay the electricity bill", "due" to "2026-12-28"))
    private val remind = ToolCall(SET_REMINDER, args("message" to "Pay the bill", "when" to "2026-12-27T09:00"))
    private val plan = ToolCall(MAKE_PLAN, mapOf("steps" to JsonArray(listOf(JsonPrimitive("Find bills"), JsonPrimitive("Add tasks")))))

    @Test
    fun `a goal shows the plan, the timeline and what really changed`() = runTest {
        val vm = viewModel(FakeToolChatFactory(calls(plan), calls(addTask), reply("Added one task.")))
        vm.goal("Make sure I don't miss any bill")
        assertThat(vm.uiState.value.pending).isNotNull()
        vm.answer(allow = true)
        val s = vm.uiState.value
        assertThat(s.running).isFalse()
        assertThat(s.plan).containsExactly("Find bills", "Add tasks")
        assertThat(s.rows.size).isEqualTo(4) // two calls, two results
        assertThat(s.end!!.summary).isEqualTo("Added one task.")
        assertThat(s.end!!.changes).containsExactly("Add task: Pay the electricity bill, due 2026-12-28")
        assertThat(s.end!!.steps).isEqualTo(3)
        assertThat(tasks.tasks.value.map { it.title }).containsExactly("Pay the electricity bill")
    }

    @Test
    fun `the rules with the remembered facts go to a new chat for every goal`() = runTest {
        val chats = FakeToolChatFactory(reply("Hi"), reply("Hi again"))
        val vm = viewModel(chats)
        vm.goal("one")
        vm.goal("two")
        assertThat(chats.started).isEqualTo(2)
        assertThat(chats.lastDeclarations.size).isEqualTo(6) // makePlan, notesBetween, listTasks, task, reminder, remember (no search here)
        assertThat(chats.lastNow).isEqualTo(now)
    }

    @Test
    fun `stop while a tool waits for Allow clears the card and keeps what already changed`() = runTest {
        val vm = viewModel(FakeToolChatFactory(calls(addTask), calls(remind)))
        vm.goal("Bills")
        vm.answer(allow = true) // the task is added, then the reminder waits
        assertThat(vm.uiState.value.pending!!.tool).isEqualTo(SET_REMINDER)
        vm.stop()
        val s = vm.uiState.value
        assertThat(s.pending).isNull()
        assertThat(s.running).isFalse()
        assertThat(s.end!!.stop).isEqualTo(StopReason.ByUser)
        assertThat(s.end!!.changes).containsExactly("Add task: Pay the electricity bill, due 2026-12-28")
        assertThat(reminders.set).isEmpty()
    }

    /** A write tool that, once approved, stays inside run() until the test releases it. */
    private class SlowWrite(val release: CompletableDeferred<Unit> = CompletableDeferred()) : YaadTool {
        override val name = "slowWrite"
        override val changesThings = true
        override val declaration = ToolDeclaration(name, "x", emptyList())
        override fun describe(args: Map<String, JsonElement>) = "Slow write"
        override suspend fun run(args: Map<String, JsonElement>): JsonObject {
            release.await()
            return buildJsonObject { put("status", "created") }
        }
    }

    @Test
    fun `stop while an approved write is still running reports it once it has finished`() = runTest {
        val slow = SlowWrite()
        val vm = GoalsViewModel(
            savedState = SavedStateHandle(), dayTools = listOf(slow), tasks = tasks, notes = FakeMeaningNoteStore(),
            memory = memory, chats = FakeToolChatFactory(calls(ToolCall("slowWrite", emptyMap()))),
            connectivity = connectivity, embedder = FakeTextEmbedder(), scheduler = FakeIndexScheduler(), now = { now },
        )
        vm.goal("Write slowly")
        vm.answer(allow = true) // the tool is now inside run()
        vm.stop()
        assertThat(vm.uiState.value.end).isNull() // not yet: the write hasn't finished
        assertThat(vm.uiState.value.running).isTrue()
        vm.onDraft("Another goal")
        vm.start() // ignored until the old job is done
        assertThat(vm.uiState.value.goal).isEqualTo("Write slowly")

        slow.release.complete(Unit)
        val s = vm.uiState.value
        assertThat(s.running).isFalse()
        assertThat(s.end!!.stop).isEqualTo(StopReason.ByUser)
        assertThat(s.end!!.changes).containsExactly("Slow write")
    }

    @Test
    fun `Don't allow on everything changes nothing`() = runTest {
        val vm = viewModel(FakeToolChatFactory(calls(addTask), reply("Done!")))
        vm.goal("Bills")
        vm.answer(allow = false)
        assertThat(vm.uiState.value.end!!.changes).isEmpty()
        assertThat(tasks.tasks.value).isEmpty()
    }

    @Test
    fun `offline is a stop, never hidden`() = runTest {
        connectivity.online = false
        val chats = FakeToolChatFactory()
        val vm = viewModel(chats)
        vm.goal("Plan my week")
        assertThat(vm.uiState.value.end!!.stop).isEqualTo(StopReason.Unreachable(AiError.OFFLINE))
    }

    @Test
    fun `the typed goal survives process death`() = runTest {
        val saved = SavedStateHandle()
        viewModel(FakeToolChatFactory(), saved).onDraft("Plan my week")
        assertThat(viewModel(FakeToolChatFactory(), saved).uiState.value.draft).isEqualTo("Plan my week")
    }

    @Test
    fun `Start is off while a goal runs`() = runTest {
        val vm = viewModel(FakeToolChatFactory(calls(addTask)))
        vm.goal("Bills")
        assertThat(vm.uiState.value.running).isTrue()
        assertThat(vm.uiState.value.canStart).isFalse()
    }
}

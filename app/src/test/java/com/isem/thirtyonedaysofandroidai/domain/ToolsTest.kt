package com.isem.thirtyonedaysofandroidai.domain

import assertk.assertFailure
import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.hasMessage
import assertk.assertions.hasSize
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isInstanceOf
import assertk.assertions.isNull
import assertk.assertions.isTrue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import org.junit.jupiter.api.Test
import java.time.Duration
import java.time.LocalDateTime

class ToolsTest {

    private val now = LocalDateTime.of(2026, 12, 19, 10, 12, 30, 500)
    private val tasks = FakeTaskStore()
    private val reminders = FakeReminders()

    private fun JsonObject.text(key: String) = this[key]?.jsonPrimitive?.content

    // --- 1. Inputs ---

    @Test
    fun `text inputs are trimmed and blank counts as missing`() {
        val a: Map<String, JsonElement> = mapOf("a" to JsonPrimitive("  hi "), "b" to JsonPrimitive("   "), "c" to JsonNull)
        assertThat(a.textOrNull("a")).isEqualTo("hi")
        assertThat(a.textOrNull("b")).isNull()
        assertThat(a.textOrNull("c")).isNull()
        assertThat(a.textOrNull("missing")).isNull()
        assertFailure { a.text("b") }.isInstanceOf<ToolError>().hasMessage("Missing \"b\". Ask the user for it.")
    }

    @Test
    fun `a number the model sends as a number still reads as text`() {
        assertThat(mapOf("due" to JsonPrimitive(5)).textOrNull("due")).isEqualTo("5")
    }

    // --- 2. searchNotes ---

    private val bill = plainNote(1, "Electricity bill", "Pay 1,840 UAH").copy(date = "2026-12-28")
    private val noDate = plainNote(2, "Plumber", "Call the plumber about the kitchen tap")
    private val notes = FakeMeaningNoteStore(listOf(bill, noDate))
    private val chunks = FakeChunkStore().apply {
        chunks.value = listOf(
            chunk(1, "Electricity bill\nPay 1,840 UAH", 1f, 0f, 0f),
            chunk(2, "Plumber\nCall the plumber about the kitchen tap", 0f, 1f, 0f),
        )
    }
    private val embedder = FakeTextEmbedder(
        mapOf("electricity bill" to floatArrayOf(1f, 0f, 0f), "kitchen plumber" to floatArrayOf(0f, 1f, 0f))
    )

    private fun TestScope.search() =
        SearchNotes(NoteIndex(notes, chunks, embedder, { 600 }, StandardTestDispatcher(testScheduler)), notes, embedder)

    @Test
    fun `search returns the matching pieces with title and date`() = runTest {
        val result = search().run(args("query" to "electricity bill"))
        val results = result["results"] as JsonArray
        assertThat(results).hasSize(1)
        assertThat(results[0].jsonObject.text("title")).isEqualTo("Electricity bill")
        assertThat(results[0].jsonObject.text("date")).isEqualTo("2026-12-28")
        assertThat(result["message"]).isNull()
    }

    @Test
    fun `a note without a date sends a JSON null, not the word null`() = runTest {
        val results = search().run(args("query" to "kitchen plumber"))["results"] as JsonArray
        assertThat(results[0].jsonObject["date"]).isEqualTo(JsonNull)
    }

    @Test
    fun `nothing found says so, so the model isn't left guessing`() = runTest {
        val result = search().run(args("query" to "wifi password"))
        assertThat(result["results"] as JsonArray).isEmpty()
        assertThat(result.text("message")).isEqualTo("No matching notes.")
    }

    @Test
    fun `without the search model the tool says it can't search`() = runTest {
        embedder.available = false
        assertFailure { search().run(args("query" to "electricity bill")) }
            .isInstanceOf<ToolError>()
            .hasMessage("Search isn't available: the search model isn't on this phone. Tell the user.")
    }

    @Test
    fun `search is a read tool and never asks`() = runTest {
        assertThat(search().changesThings).isFalse()
        assertThat(search().describe(args("query" to "bills"))).isEqualTo("Search notes for \"bills\"")
    }

    // --- 3. createTask ---

    @Test
    fun `a new task is created, the same title again already exists`() = runTest {
        val tool = CreateTask(tasks)
        assertThat(tool.run(args("title" to "Call the plumber")).text("status")).isEqualTo("created")
        assertThat(tool.run(args("title" to "call the plumber")).text("status")).isEqualTo("already exists")
        assertThat(tasks.tasks.value).hasSize(1)
    }

    @Test
    fun `a due date must be a real date`() = runTest {
        val tool = CreateTask(tasks)
        assertFailure { tool.run(args("title" to "Pay rent", "due" to "next Friday")) }
            .isInstanceOf<ToolError>().hasMessage("due must look like 2026-12-18")
        assertFailure { tool.run(args("title" to "Pay rent", "due" to "2026-02-30")) }.isInstanceOf<ToolError>()
        assertThat(tasks.tasks.value).isEmpty()
        tool.run(args("title" to "Pay rent", "due" to "2026-12-31"))
        assertThat(tasks.tasks.value.single().due).isEqualTo("2026-12-31")
    }

    @Test
    fun `a task without a title asks the user`() = runTest {
        assertFailure { CreateTask(tasks).run(args("due" to "2026-12-31")) }.hasMessage("Missing \"title\". Ask the user for it.")
    }

    @Test
    fun `the task the user approves reads like a sentence`() {
        val tool = CreateTask(tasks)
        assertThat(tool.changesThings).isTrue()
        assertThat(tool.describe(args("title" to "Call the plumber"))).isEqualTo("Add task: Call the plumber")
        assertThat(tool.describe(args("title" to "Pay rent", "due" to "2026-12-31"))).isEqualTo("Add task: Pay rent, due 2026-12-31")
    }

    @Test
    fun `due is the only optional input`() {
        assertThat(CreateTask(tasks).declaration.params.filter { it.optional }.map { it.name }).containsExactly("due")
    }

    // --- 4. setReminder ---

    private val reminder = SetReminder(reminders, now = { now }, zone = { java.time.ZoneOffset.UTC })

    @Test
    fun `a reminder waits from now until then`() = runTest {
        val result = reminder.run(args("message" to "Pay the rent", "when" to "2026-12-20T09:00"))
        assertThat(result.text("status")).isEqualTo("set")
        assertThat(result.text("when")).isEqualTo("2026-12-20T09:00")
        assertThat(reminders.set.single().wait).isEqualTo(Duration.ofHours(22).plusMinutes(47).plusSeconds(30))
    }

    @Test
    fun `a wait across the spring clock change is an hour shorter`() = runTest {
        // Kyiv moves its clocks from 03:00 to 04:00 on 2027-03-28.
        val spring = SetReminder(reminders, now = { LocalDateTime.of(2027, 3, 27, 12, 0) }, zone = { java.time.ZoneId.of("Europe/Kyiv") })
        spring.run(args("message" to "Pay the rent", "when" to "2027-03-28T12:00"))
        assertThat(reminders.set.single().wait).isEqualTo(Duration.ofHours(23))
    }

    @Test
    fun `the same reminder twice is set only once`() = runTest {
        val a = args("message" to "Pay the rent", "when" to "2026-12-20T09:00")
        reminder.run(a)
        assertThat(reminder.run(a).text("status")).isEqualTo("already set")
        assertThat(reminders.set).hasSize(1)
    }

    @Test
    fun `a time in the past is refused with the real time`() = runTest {
        assertFailure { reminder.run(args("message" to "Pay", "when" to "2026-12-18T17:00")) }
            .isInstanceOf<ToolError>()
            .hasMessage("2026-12-18T17:00 is in the past. It is now 2026-12-19T10:12:30.")
        assertThat(reminders.set).isEmpty()
    }

    @Test
    fun `more than a year away is checked with the user`() = runTest {
        assertFailure { reminder.run(args("message" to "Pay", "when" to "2027-12-22T09:00")) }
            .hasMessage("2027-12-22T09:00 is more than a year away. Check the date with the user.")
        reminder.run(args("message" to "Pay", "when" to "2027-12-20T09:00")) // 366 days and some hours: still fine, as in the course
        assertThat(reminders.set).hasSize(1)
    }

    @Test
    fun `a time that isn't a date and time is refused`() = runTest {
        listOf("tomorrow at 9", "2026-12-20", "2026-12-20 09:00").forEach { w ->
            assertFailure { reminder.run(args("message" to "Pay", "when" to w)) }.hasMessage("when must look like 2026-12-18T09:00")
        }
    }

    @Test
    fun `the reminder the user approves shows the time without the T`() {
        assertThat(reminder.describe(args("message" to "Pay the rent", "when" to "2026-12-20T09:00")))
            .isEqualTo("Remind you: Pay the rent, at 2026-12-20 09:00")
    }

    // --- 5. The gate and the runner ---

    private class Recording(override val name: String, override val changesThings: Boolean, val fail: Exception? = null) : YaadTool {
        var runs = 0
        override val declaration = ToolDeclaration(name, "test", emptyList())
        override fun describe(args: Map<String, JsonElement>) = "Do $name"
        override suspend fun run(args: Map<String, JsonElement>): JsonObject {
            runs++
            fail?.let { throw it }
            return buildJsonObject { put("status", "ok") }
        }
    }

    private fun JsonObject.error() = text("error")

    @Test
    fun `an unknown tool is an error, nothing runs`() = runTest {
        val runner = ToolRunner(emptyList(), approve = { _, _ -> error("not asked") })
        val r = runner.run(ToolCall("deleteEverything", emptyMap()))
        assertThat(r.response.error()).isEqualTo("There is no tool called deleteEverything")
        assertThat(r.step.outcome).isEqualTo(StepOutcome.NO_SUCH_TOOL)
    }

    @Test
    fun `a read tool runs without asking`() = runTest {
        val read = Recording("read", changesThings = false)
        var asked = 0
        val r = ToolRunner(listOf(read), approve = { _, _ -> asked++; true }).run(ToolCall("read", emptyMap()))
        assertThat(asked).isEqualTo(0)
        assertThat(read.runs).isEqualTo(1)
        assertThat(r.step).isEqualTo(ToolStep("read", StepOutcome.DONE, status = "ok"))
    }

    @Test
    fun `a write tool asks with its description and runs only on yes`() = runTest {
        val write = Recording("write", changesThings = true)
        val asked = mutableListOf<Pair<String, String>>()
        val yes = ToolRunner(listOf(write), approve = { tool, text -> asked += tool to text; true })
        yes.run(ToolCall("write", emptyMap()))
        assertThat(asked).containsExactly("write" to "Do write")
        assertThat(write.runs).isEqualTo(1)

        val no = ToolRunner(listOf(write), approve = { _, _ -> false }).run(ToolCall("write", emptyMap()))
        assertThat(write.runs).isEqualTo(1)
        assertThat(no.response.error()).isEqualTo("The user said no. Don't try it again.")
        assertThat(no.step.outcome).isEqualTo(StepOutcome.DECLINED)
    }

    @Test
    fun `a ToolError reaches the model word for word`() = runTest {
        val r = ToolRunner(listOf(Recording("t", false, ToolError("when must be in the future"))), { _, _ -> true })
            .run(ToolCall("t", emptyMap()))
        assertThat(r.response.error()).isEqualTo("when must be in the future")
        assertThat(r.step.outcome).isEqualTo(StepOutcome.FAILED)
    }

    @Test
    fun `any other failure hides its details from the model and logs them`() = runTest {
        val log = mutableListOf<String>()
        val r = ToolRunner(listOf(Recording("t", false, IllegalStateException("db path /data/secret"))), { _, _ -> true }, log::add)
            .run(ToolCall("t", emptyMap()))
        assertThat(r.response.error()).isEqualTo("The tool failed. Tell the user.")
        assertThat(log.single().contains("db path")).isTrue()
    }

    @Test
    fun `cancellation is not turned into an error`() = runTest {
        val runner = ToolRunner(listOf(Recording("t", false, CancellationException("left"))), { _, _ -> true })
        assertFailure { runner.run(ToolCall("t", emptyMap())) }.isInstanceOf<CancellationException>()
    }

    @Test
    fun `the gate waits for the tap and clears itself`() = runTest(UnconfinedTestDispatcher()) {
        val gate = ApprovalGate()
        val answer = async { gate.ask(SET_REMINDER, "Remind you: Pay") }
        val pending = gate.pending.value!!
        assertThat(pending.tool).isEqualTo(SET_REMINDER)
        assertThat(pending.text).isEqualTo("Remind you: Pay")
        pending.answer.complete(true)
        assertThat(answer.await()).isTrue()
        assertThat(gate.pending.value).isNull()
    }

    @Test
    fun `a cancelled wait clears the gate too`() = runTest(UnconfinedTestDispatcher()) {
        val gate = ApprovalGate()
        val answer = async { gate.ask("t", "x") }
        answer.cancel()
        assertThat(gate.pending.value).isNull()
    }

    // --- 6. One round ---

    private val connectivity = FakeConnectivity()

    private fun assistant(chats: ToolChatFactory, approve: Boolean = true, log: MutableList<String> = mutableListOf()) =
        Assistant(
            chats,
            ToolRunner(listOf(CreateTask(tasks), SetReminder(reminders, now = { now })), approve = { _, _ -> approve }),
            connectivity,
            now = { now },
            log = log::add,
        )

    @Test
    fun `with no tool needed the first answer is the answer`() = runTest {
        val chats = FakeToolChatFactory(reply("You're welcome!"))
        val r = assistant(chats).ask("thanks!")
        assertThat(r).isEqualTo(AssistantReply("You're welcome!", emptyList()))
        assertThat(chats.chat.results).isEmpty()
        assertThat(chats.lastNow).isEqualTo(now.withNano(0))
    }

    @Test
    fun `two calls at once both run and go back in one message`() = runTest {
        val chats = FakeToolChatFactory(
            calls(
                ToolCall(CREATE_TASK, args("title" to "Pay rent"), id = "a"),
                ToolCall(SET_REMINDER, args("message" to "Pay rent", "when" to "2026-12-20T09:00"), id = "b"),
            ),
            reply("Done: the task is added and the reminder is set."),
        )
        val steps = mutableListOf<ToolStep>()
        val r = assistant(chats).ask("Add rent and remind me tomorrow at 9", onStep = steps::add)
        assertThat(chats.chat.results).hasSize(1)
        assertThat(chats.chat.results.single().map { it.call.id }).containsExactly("a", "b")
        assertThat(steps.map { it.status }).containsExactly("created", "set")
        assertThat(r.steps).isEqualTo(steps)
        assertThat(r.text).isEqualTo("Done: the task is added and the reminder is set.")
        assertThat(chats.started).isEqualTo(1)
    }

    @Test
    fun `a refusal goes back to the model as the truth`() = runTest {
        val chats = FakeToolChatFactory(calls(ToolCall(CREATE_TASK, args("title" to "Call the plumber"))), reply("Okay, I didn't add it."))
        val r = assistant(chats, approve = false).ask("Add a task to call the plumber")
        assertThat(tasks.tasks.value).isEmpty()
        assertThat(chats.chat.results.single().single().response.error()).isEqualTo("The user said no. Don't try it again.")
        assertThat(r.steps.single().outcome).isEqualTo(StepOutcome.DECLINED)
    }

    @Test
    fun `a second request for a tool stops the round, as Day 20 fixes`() = runTest {
        val chats = FakeToolChatFactory(
            calls(ToolCall(CREATE_TASK, args("title" to "Pay rent"))),
            calls(ToolCall(SET_REMINDER, args("message" to "Pay rent", "when" to "2026-12-20T09:00"))),
        )
        val r = assistant(chats).ask("Add rent and remind me")
        assertThat(r.wantsAnotherTool).isTrue()
        assertThat(r.text).isEqualTo("")
        assertThat(reminders.set).isEmpty()
    }

    @Test
    fun `offline fails before any request`() = runTest {
        connectivity.online = false
        val chats = FakeToolChatFactory()
        assertFailure { assistant(chats).ask("What bills do I have?") }.isInstanceOf<AiException>()
        assertThat(chats.started).isEqualTo(0)
    }

    @Test
    fun `a busy server on the second call retries it without running the tool again`() = runTest {
        val chats = FakeToolChatFactory(
            calls(ToolCall(CREATE_TASK, args("title" to "Pay rent"))),
            AiException(AiError.SERVER_BUSY),
            reply("Added."),
        )
        val retries = mutableListOf<AiError>()
        val r = assistant(chats).ask("Add rent", onRetry = retries::add)
        assertThat(r.text).isEqualTo("Added.")
        assertThat(retries).containsExactly(AiError.SERVER_BUSY)
        assertThat(tasks.tasks.value).hasSize(1)
        assertThat(chats.chat.results).hasSize(2) // the same results sent again
    }

    @Test
    fun `the log names tools and outcomes, not the arguments`() = runTest {
        val log = mutableListOf<String>()
        val chats = FakeToolChatFactory(calls(ToolCall(CREATE_TASK, args("title" to "Secret plan"))), reply("Added."))
        assistant(chats, log = log).ask("Add my secret plan")
        assertThat(log.single()).isEqualTo("Assistant: createTask[title] -> DONE created")
    }
}

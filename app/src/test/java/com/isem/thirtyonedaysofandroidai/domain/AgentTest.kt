package com.isem.thirtyonedaysofandroidai.domain

import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isInstanceOf
import assertk.assertions.isTrue
import assertk.assertions.prop
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows

/** The course's brakes, with a scripted brain and two fake tools: no network, the same result every time. */
class AgentTest {

    private class Fake(
        override val name: String,
        override val changesThings: Boolean,
        val body: () -> JsonObject,
    ) : YaadTool {
        override val declaration = ToolDeclaration(name, "x", emptyList())
        override fun describe(args: Map<String, JsonElement>) = "do $name"
        override suspend fun run(args: Map<String, JsonElement>) = body()
    }

    private val ok = { buildJsonObject { put("status", "ok") } }
    private fun call(n: String, a: Int = 0) = ToolCall(n, mapOf("a" to JsonPrimitive(a)))
    private fun turn(vararg calls: ToolCall, tokens: Int = 100) = ModelTurn(null, calls.toList(), tokens)
    private fun answer(text: String, tokens: Int = 100) = ModelTurn(text, emptyList(), tokens)

    private fun agent(
        turns: List<Any>,
        allow: Boolean = true,
        maxSteps: Int = 8,
        maxTokens: Int = 40_000,
        online: Boolean = true,
        write: () -> JsonObject = ok,
    ): Agent {
        val it = turns.iterator()
        val tools = listOf(Fake("read", false, ok), Fake("write", true, write))
        val brain = Brain { _ ->
            when (val t = it.next()) {
                is ModelTurn -> t
                is Exception -> throw t
                else -> error("not a turn")
            }
        }
        return Agent(brain, ToolRunner(tools, approve = { _, _ -> allow }), maxSteps, maxTokens, isOnline = { online })
    }

    @Test
    fun `finishes and reports real changes`() = runTest {
        val steps = agent(listOf(turn(call("read")), turn(call("write")), answer("Done"))).run("goal").toList()
        val end = steps.last() as Step.Answer
        assertThat(end.changes).containsExactly("do write")
        assertThat(end.steps).isEqualTo(3)
        assertThat(end.tokens).isEqualTo(300)
    }

    @Test
    fun `a refused change is not reported, whatever the model says`() = runTest {
        val steps = agent(listOf(turn(call("write")), answer("Done!")), allow = false).run("goal").toList()
        val end = steps.last() as Step.Answer
        assertThat(end.text).isEqualTo("Done!") // the model claims it, the code knows better
        assertThat(end.changes).isEmpty()
        assertThat(steps.filterIsInstance<Step.Result>().single().step.outcome).isEqualTo(StepOutcome.DECLINED)
    }

    @Test
    fun `stops when stuck on the same call`() = runTest {
        val steps = agent(List(8) { turn(call("read")) }).run("goal").toList()
        val end = steps.last() as Step.Stopped
        assertThat(end.why).isEqualTo(StopReason.Stuck("read", 3))
        assertThat(steps.filterIsInstance<Step.Calling>().size).isEqualTo(2) // the third is never run
    }

    @Test
    fun `the same call with other input is not stuck`() = runTest {
        val steps = agent(listOf(turn(call("read", 1)), turn(call("read", 2)), turn(call("read", 3)), answer("ok"))).run("goal").toList()
        assertThat(steps.last()).isInstanceOf<Step.Answer>()
    }

    @Test
    fun `a real change lets the model look again`() = runTest {
        val turns = listOf(turn(call("read")), turn(call("read")), turn(call("write")), turn(call("read")), answer("ok"))
        val steps = agent(turns).run("goal").toList()
        assertThat(steps.last()).isInstanceOf<Step.Answer>()
    }

    @Test
    fun `already exists is no change, so it doesn't reset the stuck count`() = runTest {
        val already = { buildJsonObject { put("status", "already exists") } }
        val turns = listOf(turn(call("read")), turn(call("read")), turn(call("write")), turn(call("read")), answer("ok"))
        val steps = agent(turns, write = already).run("goal").toList()
        val end = steps.last() as Step.Stopped
        assertThat(end.why).isEqualTo(StopReason.Stuck("read", 3))
        assertThat(end.changes).isEmpty()
    }

    @Test
    fun `stops after the step limit with what changed so far`() = runTest {
        val steps = agent(listOf(turn(call("write", 1)), turn(call("read", 2))), maxSteps = 2).run("goal").toList()
        val end = steps.last() as Step.Stopped
        assertThat(end.why).isEqualTo(StopReason.StepLimit(2))
        assertThat(end.changes).containsExactly("do write")
    }

    @Test
    fun `stops at the token limit before running more tools`() = runTest {
        val steps = agent(listOf(turn(call("read"), tokens = 500), turn(call("write"), tokens = 600)), maxTokens = 1_000).run("goal").toList()
        val end = steps.last() as Step.Stopped
        assertThat(end.why).isEqualTo(StopReason.TokenLimit(1_100))
        assertThat(steps.filterIsInstance<Step.Calling>().map { it.tool }).containsExactly("read")
    }

    @Test
    fun `an answer over the token limit is still an answer`() = runTest {
        val steps = agent(listOf(answer("Hi", tokens = 50_000))).run("goal").toList()
        assertThat(steps.last()).isInstanceOf<Step.Answer>()
    }

    @Test
    fun `offline stops before any request`() = runTest {
        val steps = agent(emptyList(), online = false).run("goal").toList()
        assertThat(steps).containsExactly(Step.Stopped(StopReason.Unreachable(AiError.OFFLINE), emptyList(), 0, 0))
    }

    @Test
    fun `a model that can't be reached mid-goal stops with the changes so far`() = runTest {
        val blocked = AiException(AiError.BLOCKED) // permanent: no retry, so the test doesn't wait
        val steps = agent(listOf(turn(call("write")), blocked)).run("goal").toList()
        val end = steps.last() as Step.Stopped
        assertThat(end.why).isEqualTo(StopReason.Unreachable(AiError.BLOCKED))
        assertThat(end.changes).containsExactly("do write")
        assertThat(end.steps).isEqualTo(1)
    }

    @Test
    fun `a temporary error is retried and the goal goes on`() = runTest {
        val steps = agent(listOf(AiException(AiError.SERVER_BUSY), answer("Done"))).run("goal").toList()
        assertThat(steps.last()).isInstanceOf<Step.Answer>()
    }

    @Test
    fun `progress counts every reply`() = runTest {
        val steps = agent(listOf(turn(call("read")), answer("Done"))).run("goal").toList()
        assertThat(steps.filterIsInstance<Step.Progress>()).containsExactly(Step.Progress(1, 100), Step.Progress(2, 200))
    }

    @Test
    fun `the results of a turn go back together`() = runTest {
        val sent = mutableListOf<AgentMessage>()
        val turns = ArrayDeque(listOf(turn(call("read", 1), call("read", 2)), answer("ok")))
        val brain = Brain { m -> sent += m; turns.removeFirst() }
        Agent(brain, ToolRunner(listOf(Fake("read", false, ok)), approve = { _, _ -> true })).run("goal").toList()
        assertThat(sent.first()).isEqualTo(AgentMessage.Goal("goal"))
        assertThat((sent[1] as AgentMessage.Results).results.map { it.call.args["a"] })
            .containsExactly(JsonPrimitive(1), JsonPrimitive(2))
    }

    // --- The tools ---

    @Test
    fun `makePlan shows 2 to 5 steps and refuses others`() = runTest {
        var shown: List<String> = emptyList()
        val plan = MakePlan { shown = it }
        fun steps(vararg s: String) = mapOf("steps" to JsonArray(s.map(::JsonPrimitive)))
        assertThat(plan.run(steps("Find bills", " Add tasks "))["status"]).isEqualTo(JsonPrimitive("shown"))
        assertThat(shown).containsExactly("Find bills", "Add tasks")
        assertThrows<ToolError> { plan.run(steps("Only one")) }
        assertThrows<ToolError> { plan.run(steps("1", "2", "3", "4", "5", "6")) }
        assertThrows<ToolError> { plan.run(mapOf("steps" to JsonPrimitive("not a list"))) }
    }

    @Test
    fun `listTasks lists only the open tasks`() = runTest {
        val store = FakeTaskStore(
            listOf(TodoTask(1, "Pay rent", "2026-12-28"), TodoTask(2, "Old one", null, done = true), TodoTask(3, "Call mum", null)),
        )
        val result = ListTasks(store).run(emptyMap())
        val titles = result["tasks"]!!.jsonArray.map { it.jsonObject["title"] }
        assertThat(titles).containsExactly(JsonPrimitive("Pay rent"), JsonPrimitive("Call mum"))
    }

    private fun dated(id: Long, title: String, date: String?) =
        Note(id, NoteKind.OTHER, title, "text of $title", date, null, "", null)

    private fun between(from: String, to: String) = mapOf("from" to JsonPrimitive(from), "to" to JsonPrimitive(to))

    @Test
    fun `notesBetween lists the notes dated in the period, both days included, soonest first`() = runTest {
        val store = FakeMeaningNoteStore(
            listOf(
                dated(1, "Birthday", "2026-12-27"), dated(2, "Dinner", "2026-12-23"), dated(3, "Dentist", "2027-01-09"),
                dated(4, "No date", null), dated(5, "Monday", "2026-12-21"), dated(6, "Broken", "next week"),
            ),
        )
        val tool = NotesBetween(store)
        assertThat(tool.changesThings).isEqualTo(false)
        val titles = tool.run(between("2026-12-21", "2026-12-27"))["notes"]!!.jsonArray.map { it.jsonObject["title"] }
        assertThat(titles).containsExactly(JsonPrimitive("Monday"), JsonPrimitive("Dinner"), JsonPrimitive("Birthday"))
    }

    @Test
    fun `notesBetween says so when nothing is dated in the period`() = runTest {
        val result = NotesBetween(FakeMeaningNoteStore()).run(between("2026-12-21", "2026-12-27"))
        assertThat(result["message"]).isEqualTo(JsonPrimitive("No notes dated in that period."))
    }

    @Test
    fun `notesBetween refuses bad dates, a reversed period and one too long`() = runTest {
        val tool = NotesBetween(FakeMeaningNoteStore())
        assertThrows<ToolError> { tool.run(between("next monday", "2026-12-27")) }
        assertThrows<ToolError> { tool.run(between("2026-12-27", "2026-12-21")) }
        assertThrows<ToolError> { tool.run(between("2026-01-01", "2026-12-31")) }
    }

    @Test
    fun `remember saves one cleaned line and asks first`() = runTest {
        val memory = FakeFactStore()
        val tool = Remember(memory)
        assertThat(tool.changesThings).isTrue()
        tool.run(mapOf("fact" to JsonPrimitive("Prefers\nreminders   at 8 am ")))
        assertThat(memory.facts.first()).containsExactly("Prefers reminders at 8 am")
        assertThat(tool.describe(mapOf("fact" to JsonPrimitive("Likes tea")))).isEqualTo("Remember: Likes tea")
    }

    @Test
    fun `memory keeps the newest 20 and moves a repeated fact to the end`() {
        val twenty = (1..20).map { "fact $it" }
        assertThat(withFact(twenty, "fact 21")).prop(List<String>::size).isEqualTo(20)
        assertThat(withFact(twenty, "fact 21").first()).isEqualTo("fact 2")
        assertThat(withFact(listOf("a", "b"), "a")).containsExactly("b", "a")
    }

    @Test
    fun `the agent gets the course's six tools in its order, with notesBetween after the search`() {
        val day19 = listOf(
            Fake(CREATE_TASK, true, ok), Fake(SEARCH_NOTES, false, ok), Fake(SET_REMINDER, true, ok),
        )
        val names = agentTools(day19, FakeTaskStore(), FakeMeaningNoteStore(), FakeFactStore(), onPlan = {}).map { it.name }
        assertThat(names).containsExactly(MAKE_PLAN, SEARCH_NOTES, NOTES_BETWEEN, LIST_TASKS, CREATE_TASK, SET_REMINDER, REMEMBER)
    }

    @Test
    fun `the rules carry what the agent remembers`() {
        assertThat(agentRules(emptyList()).lines().last().trim()).isEqualTo("nothing yet")
        assertThat(agentRules(listOf("Likes tea", "Works Fridays")).lines().last().trim()).isEqualTo("Likes tea; Works Fridays")
    }

    @Test
    fun `changeOf counts only a write that did something new`() {
        val write = Fake("write", true, ok)
        val read = Fake("read", false, ok)
        val c = call("write")
        assertThat(changeOf(write, c, buildJsonObject { put("status", "created") })).isEqualTo("do write")
        assertThat(changeOf(write, c, buildJsonObject { put("status", "already set") })).isEqualTo(null)
        assertThat(changeOf(write, c, buildJsonObject { put("error", "no") })).isEqualTo(null)
        assertThat(changeOf(read, c, buildJsonObject { put("status", "ok") })).isEqualTo(null)
    }
}

class FakeFactStore(initial: List<String> = emptyList()) : FactStore {
    private val state = MutableStateFlow(initial)
    override val facts: Flow<List<String>> = state
    override suspend fun add(fact: String) { state.value = withFact(state.value, fact) }
    override suspend fun forget(fact: String) { state.value = state.value - fact }
    override suspend fun forgetAll() { state.value = emptyList() }
}

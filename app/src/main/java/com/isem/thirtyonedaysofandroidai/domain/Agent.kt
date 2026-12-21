package com.isem.thirtyonedaysofandroidai.domain

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit

// Day 20 "Agents": the course's loop. The model asks for tools again and again until it answers; the code
// keeps the record of what really changed and pulls four brakes: steps, tokens, the same call again (stuck)
// and a model that can't be reached. Pure Kotlin: the Firebase chat is behind [Brain] (data/ gives it).

// --- 1. The model behind a small interface ---

/** What the loop sends: the goal first, then every result of a turn together. */
sealed interface AgentMessage {
    data class Goal(val text: String) : AgentMessage
    data class Results(val results: List<ToolResult>) : AgentMessage
}

/** The loop talks to this, so a test can use a scripted brain with no network. Failures are AiExceptions. */
fun interface Brain {
    suspend fun send(message: AgentMessage): ModelTurn
}

/** A [Brain] over Day 19's [ToolChat]. */
class ToolChatBrain(private val chat: ToolChat) : Brain {
    override suspend fun send(message: AgentMessage): ModelTurn = when (message) {
        is AgentMessage.Goal -> chat.send(message.text)
        is AgentMessage.Results -> chat.sendResults(message.results)
    }
}

// --- 2. The loop ---

/** Why the loop stopped before an answer. Typed, not a string: the screen words each one. */
sealed interface StopReason {
    /** The model couldn't be reached, after the retries for a temporary error. */
    data class Unreachable(val error: AiError) : StopReason
    data class TokenLimit(val tokens: Int) : StopReason
    data class Stuck(val tool: String, val times: Int) : StopReason
    data class StepLimit(val steps: Int) : StopReason

    /** The user pressed Stop. The loop never emits it: the screen does, when it cancels the job. */
    data object ByUser : StopReason
}

sealed interface Step {
    /** A model reply came in: how many replies so far and the tokens used, for the live counter. */
    data class Progress(val steps: Int, val tokens: Int) : Step

    data class Calling(val tool: String, val args: Map<String, JsonElement>) : Step

    /** [change]: what [changeOf] found, or null. */
    data class Result(val step: ToolStep, val change: String? = null) : Step {
        val ok: Boolean get() = step.outcome == StepOutcome.DONE
    }

    data class Answer(val text: String, val changes: List<String>, val steps: Int, val tokens: Int) : Step
    data class Stopped(val why: StopReason, val changes: List<String>, val steps: Int, val tokens: Int) : Step
}

/** A tool's own status that means it did nothing: the task or the reminder was already there. */
private val NOTHING_NEW = setOf("already exists", "already set")

/**
 * What a call that ran really changed, in the words the user approved, or null: a read tool, an error, or
 * "already exists" / "already set". The loop and the screen both use it, so they always agree.
 */
fun changeOf(tool: YaadTool, call: ToolCall, response: JsonObject): String? {
    if (!tool.changesThings || "error" in response) return null
    val status = (response["status"] as? JsonPrimitive)?.contentOrNull
    return if (status in NOTHING_NEW) null else tool.describe(call.args)
}

const val MAX_STEPS = 8
const val MAX_TOKENS = 40_000

/**
 * The course's Agent. [run] is cold: every collection is a new goal. [isOnline] fails before the first
 * request, each model call goes through [withRetry] (a tool never runs twice: only the model call is
 * retried), and [onRetry] tells the screen. [log] gets one line per turn: tool names and outcomes, the
 * arguments only if [logArgs] (debug builds).
 */
class Agent(
    private val brain: Brain,
    private val runner: ToolRunner,
    private val maxSteps: Int = MAX_STEPS,
    private val maxTokens: Int = MAX_TOKENS,
    private val isOnline: () -> Boolean = { true },
    private val onRetry: (AiError) -> Unit = {},
    private val log: (String) -> Unit = {},
    private val logArgs: Boolean = false,
) {
    fun run(goal: String): Flow<Step> = flow {
        val changes = mutableListOf<String>()     // what really happened, kept by code
        val seen = HashMap<String, Int>()         // the same call again and again = stuck
        var tokens = 0
        var message: AgentMessage = AgentMessage.Goal(goal)

        suspend fun stop(why: StopReason, steps: Int) {
            log("Agent: stopped ($why) after $steps steps, $tokens tokens, ${changes.size} changes")
            emit(Step.Stopped(why, changes.toList(), steps, tokens))
        }

        if (!isOnline()) {
            stop(StopReason.Unreachable(AiError.OFFLINE), 0)
            return@flow
        }
        for (step in 1..maxSteps) {
            val turn = try {
                withRetry(onRetry = onRetry) { brain.send(message) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                stop(StopReason.Unreachable(e.aiError()), step - 1)
                return@flow
            }
            tokens += turn.tokens
            emit(Step.Progress(step, tokens))

            if (turn.calls.isEmpty()) {
                log("Agent: answered after $step steps, $tokens tokens, ${changes.size} changes")
                emit(Step.Answer(turn.text.orEmpty(), changes.toList(), step, tokens))
                return@flow
            }
            if (tokens > maxTokens) {
                stop(StopReason.TokenLimit(tokens), step)
                return@flow
            }

            val results = mutableListOf<ToolResult>()
            for (call in turn.calls) {
                val key = "${call.name} ${call.args}"
                val times = (seen[key] ?: 0) + 1
                seen[key] = times
                if (times > 2) {
                    stop(StopReason.Stuck(call.name, times), step)
                    return@flow
                }
                emit(Step.Calling(call.name, call.args))
                val result = runner.run(call)
                val tool = runner.tools.find { it.name == call.name }
                val change = if (tool != null && result.step.outcome == StepOutcome.DONE) changeOf(tool, call, result.response) else null
                if (change != null) {
                    changes += change
                    seen.clear() // something changed, so looking again is fine
                    seen[key] = times
                }
                emit(Step.Result(result.step, change))
                results += result
            }
            log("Agent: step $step " + results.joinToString { describe(it) })
            message = AgentMessage.Results(results)
        }
        stop(StopReason.StepLimit(maxSteps), maxSteps)
    }

    private fun describe(r: ToolResult): String {
        val args = if (logArgs) r.call.args.toString() else r.call.args.keys.toString()
        val end = r.step.status ?: r.step.found?.let { "$it found" } ?: r.step.error ?: ""
        return "${r.call.name}$args -> ${r.step.outcome} $end".trim()
    }
}

// --- 3. Let it plan and check its work ---

const val MAKE_PLAN = "makePlan"
const val LIST_TASKS = "listTasks"
const val REMEMBER = "remember"
const val NOTES_BETWEEN = "notesBetween"

/** Does nothing but show the plan: writing it first keeps the model on track. */
class MakePlan(private val onPlan: (List<String>) -> Unit) : YaadTool {
    override val name = MAKE_PLAN
    override val changesThings = false
    override val declaration = ToolDeclaration(
        name,
        "Show the user your plan. Call this first when a goal needs more than one step.",
        listOf(ToolParam("steps", "2 to 5 short steps", list = true)),
    )

    override fun describe(args: Map<String, JsonElement>) = "Show the plan"

    override suspend fun run(args: Map<String, JsonElement>): JsonObject {
        val steps = (args["steps"] as? JsonArray).orEmpty()
            .mapNotNull { (it as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf(String::isNotEmpty) }
        if (steps.size !in 2..5) throw ToolError("Give 2 to 5 steps")
        onPlan(steps)
        return buildJsonObject { put("status", "shown") }
    }
}

/** The open tasks, so the model sees what's there before adding and can check its work after. */
class ListTasks(private val tasks: TaskStore) : YaadTool {
    override val name = LIST_TASKS
    override val changesThings = false
    override val declaration = ToolDeclaration(
        name, "List the user's open tasks. Use it before adding tasks, and after, to check your work.", emptyList(),
    )

    override fun describe(args: Map<String, JsonElement>) = "List tasks"

    override suspend fun run(args: Map<String, JsonElement>): JsonObject {
        val open = tasks.all().first().filter { !it.done }
        return buildJsonObject {
            putJsonArray("tasks") {
                open.forEach { t -> addJsonObject { put("title", t.title); put("due", t.due) } }
            }
        }
    }
}

/**
 * The seventh tool, added after the final check: search by meaning can't answer "what's on this week",
 * because a team dinner doesn't mean "week" or "schedule". This reads the notes' own date field instead.
 * Notes whose date is only in the text are not found; the description says so.
 */
class NotesBetween(private val notes: NoteStore) : YaadTool {
    override val name = NOTES_BETWEEN
    override val changesThings = false
    override val declaration = ToolDeclaration(
        name,
        "List the user's notes dated between two days, both included, soonest first. Use it for a period " +
            "like this week or this month. It only sees notes with a saved date, so also search for things without one.",
        listOf(
            ToolParam("from", "First day as YYYY-MM-DD"),
            ToolParam("to", "Last day as YYYY-MM-DD, at most $MAX_RANGE_DAYS days after from"),
        ),
    )

    override fun describe(args: Map<String, JsonElement>) = "Notes from ${args.textOrNull("from")} to ${args.textOrNull("to")}"

    override suspend fun run(args: Map<String, JsonElement>): JsonObject {
        val from = day(args, "from")
        val to = day(args, "to")
        if (to.isBefore(from)) throw ToolError("to must not be before from")
        if (ChronoUnit.DAYS.between(from, to) > MAX_RANGE_DAYS) throw ToolError("Ask for at most $MAX_RANGE_DAYS days at a time")
        val found = notes.all().first()
            .mapNotNull { n -> n.date?.let { d -> runCatching { LocalDate.parse(d) }.getOrNull() }?.let { it to n } }
            .filter { (d, _) -> !d.isBefore(from) && !d.isAfter(to) }
            .sortedBy { (d, _) -> d }
        return buildJsonObject {
            putJsonArray("notes") {
                found.forEach { (d, n) ->
                    addJsonObject {
                        put("date", d.toString())
                        put("title", n.title)
                        put("text", n.text.take(NOTE_CHARS))
                        n.amount?.let { put("amount", it) }
                        if (n.todos.isNotBlank()) put("todos", n.todos)
                    }
                }
            }
            if (found.isEmpty()) put("message", "No notes dated in that period.")
        }
    }

    private fun day(args: Map<String, JsonElement>, key: String): LocalDate =
        runCatching { LocalDate.parse(args.text(key)) }.getOrNull() ?: throw ToolError("$key must look like 2026-12-21")

    private companion object {
        const val MAX_RANGE_DAYS = 62L
        const val NOTE_CHARS = 300
    }
}

// --- 4. A small memory ---

const val MAX_FACTS = 20
const val MAX_FACT_CHARS = 200

/** Lasting facts about the user, newest last. Each one was approved by the user (remember is a write tool). */
interface FactStore {
    val facts: Flow<List<String>>
    suspend fun add(fact: String)
    suspend fun forget(fact: String)
    suspend fun forgetAll()
}

/** The course's add: the same fact again moves to the end, and only the newest [MAX_FACTS] stay. */
fun withFact(facts: List<String>, fact: String): List<String> = (facts - fact + fact).takeLast(MAX_FACTS)

/** One line, at most [MAX_FACT_CHARS]: a fact goes into the system instruction, so no line breaks. */
fun cleanFact(fact: String): String = fact.replace(Regex("\\s+"), " ").trim().take(MAX_FACT_CHARS)

class Remember(private val memory: FactStore) : YaadTool {
    override val name = REMEMBER
    override val changesThings = true // the user sees and approves every memory
    override val declaration = ToolDeclaration(
        name,
        "Save one lasting fact or preference about the user, like \"prefers reminders at 8 am\". " +
            "Not for tasks, dates or anything already in the notes.",
        listOf(ToolParam("fact", "One short sentence")),
    )

    override fun describe(args: Map<String, JsonElement>) = "Remember: ${args.textOrNull("fact")?.let(::cleanFact)}"

    override suspend fun run(args: Map<String, JsonElement>): JsonObject {
        val fact = cleanFact(args.text("fact"))
        if (fact.isEmpty()) throw ToolError("Missing \"fact\". Ask the user for it.")
        memory.add(fact)
        return buildJsonObject { put("status", "saved") }
    }
}

// --- 5. Wire it together ---

/**
 * The course's six tools in its order (makePlan, Day 19's search, listTasks, Day 19's task and reminder, remember),
 * with notesBetween after the search. [onPlan] belongs to one goal, so the list is made per goal.
 */
fun agentTools(
    dayTools: List<YaadTool>,
    tasks: TaskStore,
    notes: NoteStore,
    memory: FactStore,
    onPlan: (List<String>) -> Unit,
): List<YaadTool> {
    val (search, others) = dayTools.partition { it.name == SEARCH_NOTES }
    return listOf(MakePlan(onPlan)) + search + NotesBetween(notes) + ListTasks(tasks) + others + Remember(memory)
}

/** The course's rules, added to Day 19's tool instruction, plus three sentences from the final check (search, no Markdown, say it can't). */
fun agentRules(facts: List<String>): String = """
    Work towards the user's goal in small steps:
    1. If it needs more than one step, call makePlan first.
    2. Look things up before you act. Act on facts from the notes, not guesses.
       Search for concrete things (a bill, an appointment, a birthday, a date), not general words like "week" or "schedule".
    3. If a tool returns an error, read it and fix the input, or tell the user. Don't repeat the same call.
    4. After you add tasks, call listTasks and check they are right.
    5. Finish with a short summary: what you did, what you skipped and why. Plain text, no Markdown.
    6. If none of your tools can do what the user asks, say so plainly instead of asking for details.

    What you remember about the user:
    ${facts.joinToString("; ").ifEmpty { "nothing yet" }}
""".trimIndent()

suspend fun newAgent(
    dayTools: List<YaadTool>,
    tasks: TaskStore,
    notes: NoteStore,
    memory: FactStore,
    chats: ToolChatFactory,
    approve: suspend (tool: String, text: String) -> Boolean,
    now: LocalDateTime,
    onPlan: (List<String>) -> Unit = {},
    onRan: (tool: YaadTool, call: ToolCall, response: JsonObject) -> Unit = { _, _, _ -> },
    extraRules: String = "",
    maxSteps: Int = MAX_STEPS,
    isOnline: () -> Boolean = { true },
    onRetry: (AiError) -> Unit = {},
    log: (String) -> Unit = {},
    logArgs: Boolean = false,
): Agent {
    val runner = ToolRunner(agentTools(dayTools, tasks, notes, memory, onPlan), approve = approve, log = log, onRan = onRan)
    val rules = agentRules(memory.facts.first()) + if (extraRules.isEmpty()) "" else "\n\n$extraRules"
    val chat = chats.start(runner.declarations, now, rules)
    return Agent(ToolChatBrain(chat), runner, maxSteps = maxSteps, isOnline = isOnline, onRetry = onRetry, log = log, logArgs = logArgs)
}

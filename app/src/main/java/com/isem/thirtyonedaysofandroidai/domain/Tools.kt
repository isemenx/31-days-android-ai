package com.isem.thirtyonedaysofandroidai.domain

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit

// Day 19 "AI that acts": the model asks for a tool, this code checks the request, the user approves
// anything that changes something, and only then does it run. Pure Kotlin: Firebase's FunctionDeclaration
// and FunctionCallPart are made from these types in data/Tools.kt. Tool inputs and results are Kotlin's
// JSON types (kotlinx-serialization-json, plain Kotlin), the ones Firebase hands over.

// --- 1. What a tool is ---

/** One input of a tool, as the model sees it: text, or with [list] a list of texts (Day 20's makePlan). */
data class ToolParam(val name: String, val description: String, val optional: Boolean = false, val list: Boolean = false)

/** What the model sees: the name, when to use the tool, and its inputs. data/ turns it into a FunctionDeclaration. */
data class ToolDeclaration(val name: String, val description: String, val params: List<ToolParam>)

interface YaadTool {
    val name: String
    val changesThings: Boolean            // true: ask the user first
    val declaration: ToolDeclaration      // what the model sees
    fun describe(args: Map<String, JsonElement>): String // what the user sees
    suspend fun run(args: Map<String, JsonElement>): JsonObject
}

/** A message the model can read and act on, like "when must be in the future". */
class ToolError(message: String) : Exception(message)

fun Map<String, JsonElement>.textOrNull(key: String): String? =
    (this[key] as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }

fun Map<String, JsonElement>.text(key: String): String =
    textOrNull(key) ?: throw ToolError("Missing \"$key\". Ask the user for it.")

const val SEARCH_NOTES = "searchNotes"
const val CREATE_TASK = "createTask"
const val SET_REMINDER = "setReminder"

/** The intent extra on a reminder's tap: the app opens Yaad on the Tasks screen. */
const val OPEN_TASKS_EXTRA = "open_tasks"

// --- 2. Tool 1: search the notes ---

/** A read tool, so it never asks. It wraps Day 18's [gather], so it finds what Ask finds. */
class SearchNotes(
    private val index: NoteIndex,
    private val notes: NoteStore,
    private val embedder: TextEmbedder,
) : YaadTool {
    override val name = SEARCH_NOTES
    override val changesThings = false
    override val declaration = ToolDeclaration(
        name,
        "Search the user's saved notes by meaning. Use it for any question about bills, invites, " +
            "dates, plans or anything the user may have saved. Returns up to 5 matching pieces.",
        listOf(ToolParam("query", "What to look for, for example: electricity bill due date")),
    )

    override fun describe(args: Map<String, JsonElement>) = "Search notes for \"${args.textOrNull("query")}\""

    override suspend fun run(args: Map<String, JsonElement>): JsonObject {
        val query = args.text("query")
        // Without the EmbeddingGemma file nothing can be searched: "No matching notes" would be a lie.
        if (!embedder.isAvailable) throw ToolError("Search isn't available: the search model isn't on this phone. Tell the user.")
        val sources = gather(query, index, notes)
        return buildJsonObject {
            putJsonArray("results") {
                sources.forEach { s ->
                    addJsonObject {
                        put("title", s.note.title)
                        put("date", s.note.date)
                        put("text", s.text)
                    }
                }
            }
            if (sources.isEmpty()) put("message", "No matching notes.")
        }
    }
}

// --- 3. Tool 2: add a task ---

data class TodoTask(val id: Long = 0, val title: String, val due: String?, val done: Boolean = false)

/** The to-do list. The title is unique (case ignored), so the same task can't be added twice. */
interface TaskStore {
    /** Tasks with a due date first, soonest first; then the rest. */
    fun all(): Flow<List<TodoTask>>

    /** False if a task with this title already exists. */
    suspend fun add(title: String, due: String?): Boolean

    suspend fun setDone(id: Long, done: Boolean)
}

/** A write tool. The result tells the model the truth: "created" or "already exists". */
class CreateTask(private val tasks: TaskStore) : YaadTool {
    override val name = CREATE_TASK
    override val changesThings = true
    override val declaration = ToolDeclaration(
        name,
        "Add one task to the user's to-do list. It does not send a notification; use setReminder for that.",
        listOf(
            ToolParam("title", "What to do, under 10 words"),
            ToolParam("due", "Due date as YYYY-MM-DD. Leave out if there is none", optional = true),
        ),
    )

    override fun describe(args: Map<String, JsonElement>) =
        "Add task: ${args.textOrNull("title")}" + (args.textOrNull("due")?.let { ", due $it" } ?: "")

    override suspend fun run(args: Map<String, JsonElement>): JsonObject {
        val due = args.textOrNull("due")
        if (due != null && runCatching { LocalDate.parse(due) }.isFailure) {
            throw ToolError("due must look like 2026-12-18")
        }
        val created = tasks.add(title = args.text("title"), due = due)
        return buildJsonObject { put("status", if (created) "created" else "already exists") }
    }
}

// --- 4. Tool 3: set a reminder ---

/** Shows a notification later (WorkManager in data/). */
interface ReminderScheduler {
    /**
     * Shows [message] after [wait]. The same [at] and [message] again is the same reminder: false, and
     * nothing new is scheduled, while the first one is still waiting.
     */
    suspend fun schedule(at: LocalDateTime, message: String, wait: Duration): Boolean
}

/**
 * A write tool. The course's checks on the time, with the clock injected: [now] is the phone's local time,
 * [zone] its time zone.
 * Unlike the course, the same reminder twice says "already set", because WorkManager kept the first.
 */
class SetReminder(
    private val reminders: ReminderScheduler,
    private val now: () -> LocalDateTime = LocalDateTime::now,
    private val zone: () -> ZoneId = ZoneId::systemDefault,
) : YaadTool {
    override val name = SET_REMINDER
    override val changesThings = true
    override val declaration = ToolDeclaration(
        name,
        // The final check's one changed sentence: without it, "Remind me to pay the rent yesterday at 5" searched
        // the notes for rent and asked for a date instead of calling this tool, which says the time has passed.
        "Show a notification on this phone at a date and time. " +
            "Call it as soon as the user gives a time, without searching the notes first: it checks the time itself.",
        listOf(
            ToolParam("message", "The reminder text, under 12 words"),
            ToolParam("when", "Local date and time as YYYY-MM-DDTHH:MM, for example 2026-12-18T09:00"),
        ),
    )

    override fun describe(args: Map<String, JsonElement>) =
        "Remind you: ${args.textOrNull("message")}, at ${args.textOrNull("when")?.replace('T', ' ')}"

    override suspend fun run(args: Map<String, JsonElement>): JsonObject {
        val message = args.text("message")
        val at = runCatching { LocalDateTime.parse(args.text("when")) }.getOrNull()
            ?: throw ToolError("when must look like 2026-12-18T09:00")
        val current = now().truncatedTo(ChronoUnit.SECONDS)
        // Through the phone's time zone: a wait across a clock change (March, October) is 23 or 25 hours a day,
        // and WorkManager waits real time. Between two LocalDateTimes every day would be 24 hours.
        val wait = Duration.between(current.atZone(zone()), at.atZone(zone()))
        if (wait.isNegative) throw ToolError("$at is in the past. It is now $current.")
        if (wait.toDays() > 366) throw ToolError("$at is more than a year away. Check the date with the user.")
        val set = reminders.schedule(at, message, wait)
        return buildJsonObject {
            put("status", if (set) "set" else "already set")
            put("when", at.toString())
        }
    }
}

// --- 5. The gate and the runner ---

/** The tool waits here until the user taps Allow or Don't allow. [tool] lets the screen ask for the notification permission. */
class ApprovalGate {
    class Request(val tool: String, val text: String, val answer: CompletableDeferred<Boolean>)

    private val _pending = MutableStateFlow<Request?>(null)
    val pending: StateFlow<Request?> = _pending.asStateFlow()

    suspend fun ask(tool: String, text: String): Boolean {
        val request = Request(tool, text, CompletableDeferred())
        _pending.value = request
        try {
            return request.answer.await()
        } finally {
            _pending.value = null
        }
    }
}

/** A function call as the model sent it. [id] goes back with its result. */
data class ToolCall(val name: String, val args: Map<String, JsonElement>, val id: String? = null)

/** How a call ended, for the small grey line on the screen. */
enum class StepOutcome { DONE, DECLINED, FAILED, NO_SUCH_TOOL }

/**
 * What ran. [status] is the tool's own "status" ("created", "already exists", "set", "already set"),
 * [found] how many notes a search returned (or how many open tasks or dated notes); [error] is the message the model got.
 */
data class ToolStep(
    val tool: String,
    val outcome: StepOutcome,
    val status: String? = null,
    val found: Int? = null,
    val error: String? = null,
)

/** A call, what the model gets back, and what the screen shows. */
data class ToolResult(val call: ToolCall, val response: JsonObject, val step: ToolStep)

/**
 * Every call goes through one door: the tool must exist, a tool that changes something asks the user,
 * and every problem becomes a clear error for the model. Nothing here trusts the model.
 * [log] gets the real exception for a failure, which the model never sees.
 */
class ToolRunner(
    val tools: List<YaadTool>,
    private val approve: suspend (tool: String, text: String) -> Boolean,
    private val log: (String) -> Unit = {},
    /** Hears every tool that ran to the end (Day 20 records the changes here). */
    private val onRan: (tool: YaadTool, call: ToolCall, response: JsonObject) -> Unit = { _, _, _ -> },
) {
    val declarations: List<ToolDeclaration> get() = tools.map { it.declaration }

    suspend fun run(call: ToolCall): ToolResult {
        val tool = tools.find { it.name == call.name }
            ?: return failed(call, StepOutcome.NO_SUCH_TOOL, "There is no tool called ${call.name}")
        return try {
            if (tool.changesThings && !approve(tool.name, tool.describe(call.args))) {
                failed(call, StepOutcome.DECLINED, "The user said no. Don't try it again.")
            } else {
                // Once approved, the tool finishes and is heard even if the user stops the job meanwhile:
                // otherwise a task could be written to Room and never reported.
                val response = withContext(NonCancellable) { tool.run(call.args).also { onRan(tool, call, it) } }
                val step = ToolStep(
                    tool = tool.name,
                    outcome = StepOutcome.DONE,
                    status = (response["status"] as? JsonPrimitive)?.contentOrNull,
                    found = ((response["results"] ?: response["tasks"] ?: response["notes"]) as? JsonArray)?.size,
                )
                ToolResult(call, response, step)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: ToolError) {
            failed(call, StepOutcome.FAILED, e.message!!) // safe to show the model: you wrote it
        } catch (e: Exception) {
            log("Tool ${call.name} failed: $e")
            failed(call, StepOutcome.FAILED, "The tool failed. Tell the user.") // the details stay in the log
        }
    }

    private fun failed(call: ToolCall, outcome: StepOutcome, text: String) =
        ToolResult(call, buildJsonObject { put("error", text) }, ToolStep(call.name, outcome, error = text))
}

// --- 6. Give the tools to Gemini ---

/** What the model sent back: its text, or the tools it wants run, and the tokens the request used (Day 20's brake). */
data class ModelTurn(val text: String?, val calls: List<ToolCall>, val tokens: Int = 0)

/** One chat with the tools. data/ backs it with a Firebase chat. Failures are AiExceptions. */
interface ToolChat {
    suspend fun send(message: String): ModelTurn

    /** Every result back together, in one message. */
    suspend fun sendResults(results: List<ToolResult>): ModelTurn
}

/** A new chat for every message, as the course's askOnce does. [now] goes into the system instruction. */
fun interface ToolChatFactory {
    fun start(declarations: List<ToolDeclaration>, now: LocalDateTime, extraRules: String): ToolChat
}

/** The answer of one round, and what ran on the way. [wantsAnotherTool]: the model asked again, which is Day 20. */
data class AssistantReply(val text: String, val steps: List<ToolStep>, val wantsAnotherTool: Boolean = false)

/**
 * The course's askOnce: the model asks, the runner runs the tools, the model answers. One round only.
 * Offline fails before the request; each model call goes through [withRetry], and a retry of the second
 * call never runs a tool again. [onStep] hears each tool as it finishes, so the screen shows it at once.
 * [log] gets one line per call: tool names and outcomes, plus the arguments if [logArgs] (debug builds).
 */
class Assistant(
    private val chats: ToolChatFactory,
    private val runner: ToolRunner,
    private val connectivity: Connectivity,
    private val now: () -> LocalDateTime = LocalDateTime::now,
    private val log: (String) -> Unit = {},
    private val logArgs: Boolean = false,
    private val extraRules: String = "", // empty today; Day 20 uses it
) {
    suspend fun ask(
        message: String,
        onStep: (ToolStep) -> Unit = {},
        onRetry: (AiError) -> Unit = {},
    ): AssistantReply {
        if (!connectivity.isOnline()) throw AiException(AiError.OFFLINE)
        val chat = chats.start(runner.declarations, now().withNano(0), extraRules)
        val first = withRetry(onRetry = onRetry) { chat.send(message) }
        if (first.calls.isEmpty()) {
            log("Assistant: no tool" + if (logArgs) " for \"$message\"" else "")
            return AssistantReply(first.text.orEmpty(), emptyList())
        }
        val results = first.calls.map { call -> runner.run(call).also { onStep(it.step) } }
        log("Assistant: " + results.joinToString { describe(it) } + if (logArgs) " for \"$message\"" else "")
        // Send every result back together, in one message.
        val second = withRetry(onRetry = onRetry) { chat.sendResults(results) }
        if (second.calls.isNotEmpty()) log("Assistant: the model wants another tool: " + second.calls.joinToString { it.name })
        return AssistantReply(second.text.orEmpty(), results.map { it.step }, wantsAnotherTool = second.calls.isNotEmpty())
    }

    private fun describe(r: ToolResult): String {
        val args = if (logArgs) r.call.args.toString() else r.call.args.keys.toString()
        val end = r.step.status ?: r.step.found?.let { "$it found" } ?: r.step.error ?: ""
        return "${r.call.name}$args -> ${r.step.outcome} $end".trim()
    }
}

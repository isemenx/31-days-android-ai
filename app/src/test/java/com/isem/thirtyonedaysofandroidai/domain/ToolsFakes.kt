package com.isem.thirtyonedaysofandroidai.domain

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import java.time.Duration
import java.time.LocalDateTime

/** Titles are unique ignoring case, like the NOCASE index. */
class FakeTaskStore(tasks: List<TodoTask> = emptyList()) : TaskStore {
    val tasks = MutableStateFlow(tasks)
    private var nextId = (tasks.maxOfOrNull { it.id } ?: 0) + 1

    override fun all(): Flow<List<TodoTask>> = tasks

    override suspend fun add(title: String, due: String?): Boolean {
        if (tasks.value.any { it.title.equals(title, ignoreCase = true) }) return false
        tasks.value = tasks.value + TodoTask(nextId++, title, due)
        return true
    }

    override suspend fun setDone(id: Long, done: Boolean) {
        tasks.value = tasks.value.map { if (it.id == id) it.copy(done = done) else it }
    }
}

/** Keeps every reminder; the same time and text again is refused, like the unique work name. */
class FakeReminders : ReminderScheduler {
    data class Set(val at: LocalDateTime, val message: String, val wait: Duration)

    val set = mutableListOf<Set>()

    override suspend fun schedule(at: LocalDateTime, message: String, wait: Duration): Boolean {
        if (set.any { it.at == at && it.message == message }) return false
        set += Set(at, message, wait)
        return true
    }
}

/** Plays back [turns] in order; a turn that is an exception is thrown instead. */
class FakeToolChat(private val turns: ArrayDeque<Any>) : ToolChat {
    val messages = mutableListOf<String>()
    val results = mutableListOf<List<ToolResult>>()

    override suspend fun send(message: String): ModelTurn {
        messages += message
        return next()
    }

    override suspend fun sendResults(results: List<ToolResult>): ModelTurn {
        this.results += results
        return next()
    }

    private fun next(): ModelTurn = when (val t = turns.removeFirst()) {
        is ModelTurn -> t
        is Exception -> throw t
        else -> error("Not a turn: $t")
    }
}

class FakeToolChatFactory(vararg turns: Any) : ToolChatFactory {
    val chat = FakeToolChat(ArrayDeque(turns.toList()))
    var started = 0
    var lastNow: LocalDateTime? = null
    var lastDeclarations: List<ToolDeclaration> = emptyList()
    var lastRules: String = ""

    override fun start(declarations: List<ToolDeclaration>, now: LocalDateTime, extraRules: String): ToolChat {
        started++
        lastRules = extraRules
        lastNow = now
        lastDeclarations = declarations
        return chat
    }
}

fun args(vararg pairs: Pair<String, String>): Map<String, JsonElement> = pairs.associate { (k, v) -> k to JsonPrimitive(v) }

fun reply(text: String) = ModelTurn(text, emptyList())

fun calls(vararg calls: ToolCall) = ModelTurn(null, calls.toList())

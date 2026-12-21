package com.isem.thirtyonedaysofandroidai.presentation.yaad

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.isem.thirtyonedaysofandroidai.domain.AiError
import com.isem.thirtyonedaysofandroidai.domain.ApprovalGate
import com.isem.thirtyonedaysofandroidai.domain.Connectivity
import com.isem.thirtyonedaysofandroidai.domain.FactStore
import com.isem.thirtyonedaysofandroidai.domain.IndexScheduler
import com.isem.thirtyonedaysofandroidai.domain.ListTasks
import com.isem.thirtyonedaysofandroidai.domain.NoteStore
import com.isem.thirtyonedaysofandroidai.domain.SEARCH_NOTES
import com.isem.thirtyonedaysofandroidai.domain.Step
import com.isem.thirtyonedaysofandroidai.domain.StopReason
import com.isem.thirtyonedaysofandroidai.domain.TaskStore
import com.isem.thirtyonedaysofandroidai.domain.TextEmbedder
import com.isem.thirtyonedaysofandroidai.domain.ToolBridge
import com.isem.thirtyonedaysofandroidai.domain.TOO_LATE
import com.isem.thirtyonedaysofandroidai.domain.ToolCall
import com.isem.thirtyonedaysofandroidai.domain.ToolChatFactory
import com.isem.thirtyonedaysofandroidai.domain.ToolRunner
import com.isem.thirtyonedaysofandroidai.domain.ToolStep
import com.isem.thirtyonedaysofandroidai.domain.VOICE_RULES
import com.isem.thirtyonedaysofandroidai.domain.VoiceConsentStore
import com.isem.thirtyonedaysofandroidai.domain.VoiceRoute
import com.isem.thirtyonedaysofandroidai.domain.YaadTool
import com.isem.thirtyonedaysofandroidai.domain.aiError
import com.isem.thirtyonedaysofandroidai.domain.doneStep
import com.isem.thirtyonedaysofandroidai.domain.newAgent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.JsonElement
import java.time.LocalDateTime

sealed interface TalkAnswer {
    data class Said(val text: String) : TalkAnswer
    data class Stopped(val why: StopReason) : TalkAnswer
}

data class HappenedLine(val id: Int, val step: ToolStep, val args: Map<String, JsonElement>)

data class TalkUiState(
    /** Null while loading; false shows the notice. */
    val agreed: Boolean? = null,
    val heard: String? = null,
    val thinking: Boolean = false,
    val answer: TalkAnswer? = null,
    val happened: List<HappenedLine> = emptyList(),
    val pending: PendingApproval? = null,
    val retrying: AiError? = null,
    val firstSoundMs: Long? = null,
    val notificationsOff: Boolean = false,
)

class TalkViewModel(
    private val dayTools: List<YaadTool>,
    private val tasks: TaskStore,
    private val notes: NoteStore,
    private val memory: FactStore,
    private val chats: ToolChatFactory,
    private val connectivity: Connectivity,
    private val consent: VoiceConsentStore,
    private val embedder: TextEmbedder,
    private val scheduler: IndexScheduler,
    private val route: VoiceRoute = VoiceRoute.PHONE,
    private val bridge: ToolBridge = ToolBridge { _, _ -> },
    private val now: () -> LocalDateTime = LocalDateTime::now,
    private val log: (String) -> Unit = {},
    private val logText: Boolean = false,
) : ViewModel() {

    private val gate = ApprovalGate()

    private val _uiState = MutableStateFlow(TalkUiState())
    val uiState: StateFlow<TalkUiState> = _uiState.asStateFlow()

    private var job: Deferred<TalkAnswer>? = null
    /** A cancelled phrase must not clear the state of the one that replaced it. */
    private var phrase = 0
    private var serving: Job? = null
    private var servedChannel: String? = null

    private val runner = ToolRunner(
        dayTools.filter { it.name == SEARCH_NOTES } + ListTasks(tasks) + dayTools.filter { it.name != SEARCH_NOTES },
        approve = gate::ask,
        log = log,
        // Runs inside the NonCancellable write, so a write that ends after the timeout is still reported.
        onRan = { _, call, response -> call.id?.let { ran[it] = response } },
    )
    private val ran = mutableMapOf<String, JsonObject>()
    private var nextId = 1

    init {
        viewModelScope.launch {
            gate.pending.collect { request ->
                _uiState.update { it.copy(pending = request?.let { r -> PendingApproval(r.tool, r.text) }) }
            }
        }
        viewModelScope.launch { consent.agreed(route).collect { agreed -> _uiState.update { it.copy(agreed = agreed) } } }
        if (embedder.isAvailable) scheduler.indexSoon()
    }

    fun agree() {
        viewModelScope.launch { consent.agree(route) }
    }

    suspend fun reply(heard: String): TalkAnswer {
        job?.cancel()
        val run = viewModelScope.async { think(heard.trim()) }
        job = run
        return run.await()
    }

    private suspend fun think(heard: String): TalkAnswer {
        val mine = ++phrase
        _uiState.update { it.copy(heard = heard, thinking = true, answer = null, retrying = null, firstSoundMs = null) }
        log("Talk: heard ${heard.length} chars" + if (logText) ": $heard" else "")
        var calling: Map<String, JsonElement> = emptyMap()
        val end: TalkAnswer = try {
            val agent = newAgent(
                dayTools, tasks, notes, memory, chats,
                approve = gate::ask,
                now = now().withNano(0),
                extraRules = VOICE_RULES,
                isOnline = connectivity::isOnline,
                onRetry = { error -> _uiState.update { it.copy(retrying = error) } },
                log = log,
                logArgs = logText,
            )
            var last: TalkAnswer = TalkAnswer.Stopped(StopReason.StepLimit(0))
            agent.run(heard).collect { step ->
                when (step) {
                    is Step.Calling -> calling = step.args
                    is Step.Result -> _uiState.update { it.copy(happened = it.happened + HappenedLine(nextId++, step.step, calling)) }
                    is Step.Answer -> last = TalkAnswer.Said(step.text)
                    is Step.Stopped -> last = TalkAnswer.Stopped(step.why)
                    is Step.Progress -> _uiState.update { it.copy(retrying = null) }
                }
            }
            last
        } catch (e: CancellationException) {
            if (mine == phrase) _uiState.update { it.copy(thinking = false, retrying = null) }
            throw e
        } catch (e: Exception) {
            log("Talk: failed outside the loop: ${e::class.simpleName}")
            TalkAnswer.Stopped(StopReason.Unreachable(e.aiError()))
        }
        log("Talk: " + if (end is TalkAnswer.Stopped) "stopped (${end.why})" else "answered")
        _uiState.update { it.copy(thinking = false, retrying = null, answer = end) }
        return end
    }

    fun onChannel(channel: String?) {
        if (channel == servedChannel) return
        serving?.cancel()
        servedChannel = channel
        serving = channel?.let {
            viewModelScope.launch { bridge.serve(it, ::runForAgent) }
        }
    }

    private suspend fun runForAgent(call: ToolCall, msLeft: Long): JsonObject {
        val result = withTimeoutOrNull(msLeft) { runner.run(call) }
        val response = result?.response ?: call.id?.let { ran[it] } ?: buildJsonObject { put("error", TOO_LATE) }
        val step = result?.step ?: call.id?.let { ran[it] }?.let { doneStep(call.name, it) }
        call.id?.let { ran.remove(it) }
        if (step != null) _uiState.update { s -> s.copy(happened = s.happened + HappenedLine(nextId++, step, call.args)) }
        return response
    }

    fun endSession() {
        job?.cancel()
        job = null
        onChannel(null)
        ran.clear()
    }

    fun onFirstSound(ms: Long) {
        log("Talk: first sound after $ms ms")
        _uiState.update { it.copy(firstSoundMs = ms) }
    }

    fun answer(allow: Boolean) {
        gate.pending.value?.answer?.complete(allow)
    }

    fun onNotificationPermission(granted: Boolean) {
        if (!granted) _uiState.update { it.copy(notificationsOff = true) }
    }
}

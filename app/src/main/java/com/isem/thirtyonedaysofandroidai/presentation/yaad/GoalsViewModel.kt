package com.isem.thirtyonedaysofandroidai.presentation.yaad

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.isem.thirtyonedaysofandroidai.domain.Agent
import com.isem.thirtyonedaysofandroidai.domain.AiError
import com.isem.thirtyonedaysofandroidai.domain.ApprovalGate
import com.isem.thirtyonedaysofandroidai.domain.Connectivity
import com.isem.thirtyonedaysofandroidai.domain.FactStore
import com.isem.thirtyonedaysofandroidai.domain.IndexScheduler
import com.isem.thirtyonedaysofandroidai.domain.MAX_STEPS
import com.isem.thirtyonedaysofandroidai.domain.NoteStore
import com.isem.thirtyonedaysofandroidai.domain.Step
import com.isem.thirtyonedaysofandroidai.domain.StopReason
import com.isem.thirtyonedaysofandroidai.domain.TaskStore
import com.isem.thirtyonedaysofandroidai.domain.TextEmbedder
import com.isem.thirtyonedaysofandroidai.domain.ToolChatBrain
import com.isem.thirtyonedaysofandroidai.domain.ToolChatFactory
import com.isem.thirtyonedaysofandroidai.domain.ToolRunner
import com.isem.thirtyonedaysofandroidai.domain.ToolStep
import com.isem.thirtyonedaysofandroidai.domain.YaadTool
import com.isem.thirtyonedaysofandroidai.domain.agentRules
import com.isem.thirtyonedaysofandroidai.domain.agentTools
import com.isem.thirtyonedaysofandroidai.domain.aiError
import com.isem.thirtyonedaysofandroidai.domain.changeOf
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonElement
import java.time.LocalDateTime

sealed interface TimelineRow {
    val id: Int

    data class Calling(override val id: Int, val tool: String, val args: Map<String, JsonElement>) : TimelineRow
    data class Done(override val id: Int, val step: ToolStep) : TimelineRow
}

/** How a goal ended: an answer ([summary]) or a stop ([stop]), with what really changed either way. */
data class GoalEnd(
    val summary: String?,
    val stop: StopReason?,
    val changes: List<String>,
    val steps: Int,
    val tokens: Int,
)

data class GoalsUiState(
    val draft: String = "",
    /** The goal being run or last run. */
    val goal: String? = null,
    val running: Boolean = false,
    val plan: List<String> = emptyList(),
    val rows: List<TimelineRow> = emptyList(),
    val steps: Int = 0,
    val tokens: Int = 0,
    /** Changes recorded the moment a tool finished; the source of truth for a Stop. */
    val changes: List<String> = emptyList(),
    val retrying: AiError? = null,
    val pending: PendingApproval? = null,
    val end: GoalEnd? = null,
    val notificationsOff: Boolean = false,
) {
    val canStart: Boolean get() = draft.isNotBlank() && !running
}

/**
 * Day 20, Goals: every Start makes a new chat and a new [Agent], so one goal can't confuse the next.
 * The gate lives here, so rotation keeps the timeline and a waiting Allow card.
 */
class GoalsViewModel(
    private val savedState: SavedStateHandle,
    private val dayTools: List<YaadTool>,
    private val tasks: TaskStore,
    private val notes: NoteStore,
    private val memory: FactStore,
    private val chats: ToolChatFactory,
    private val connectivity: Connectivity,
    private val embedder: TextEmbedder,
    private val scheduler: IndexScheduler,
    private val now: () -> LocalDateTime = LocalDateTime::now,
    private val log: (String) -> Unit = {},
    private val logArgs: Boolean = false,
    private val maxSteps: Int = MAX_STEPS,
) : ViewModel() {

    private val gate = ApprovalGate()

    private val _uiState = MutableStateFlow(GoalsUiState(draft = savedState[DRAFT_KEY] ?: ""))
    val uiState: StateFlow<GoalsUiState> = _uiState.asStateFlow()

    private var job: Job? = null
    private var nextId = 1

    init {
        viewModelScope.launch {
            gate.pending.collect { request ->
                _uiState.update { it.copy(pending = request?.let { r -> PendingApproval(r.tool, r.text) }) }
            }
        }
        if (embedder.isAvailable) scheduler.indexSoon()
    }

    fun onDraft(text: String) {
        savedState[DRAFT_KEY] = text
        _uiState.update { it.copy(draft = text) }
    }

    fun startExample(text: String) {
        onDraft(text)
        start()
    }

    fun start() {
        val state = _uiState.value
        if (!state.canStart || job?.isActive == true) return
        val goal = state.draft.trim()
        _uiState.update { GoalsUiState(draft = it.draft, goal = goal, running = true, notificationsOff = it.notificationsOff) }
        job = viewModelScope.launch {
            val tools = agentTools(dayTools, tasks, notes, memory, onPlan = { plan -> _uiState.update { it.copy(plan = plan) } })
            val runner = ToolRunner(
                tools,
                approve = gate::ask,
                log = log,
                onRan = { tool, call, response ->
                    changeOf(tool, call, response)?.let { change -> _uiState.update { it.copy(changes = it.changes + change) } }
                },
            )
            try {
                val chat = chats.start(runner.declarations, now().withNano(0), agentRules(memory.facts.first()))
                val agent = Agent(
                    ToolChatBrain(chat),
                    runner,
                    maxSteps = maxSteps,
                    isOnline = connectivity::isOnline,
                    onRetry = { error -> _uiState.update { it.copy(retrying = error) } },
                    log = log,
                    logArgs = logArgs,
                )
                agent.run(goal).collect(::onStep)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // The loop turns model errors into Stopped itself; this is anything else (the chat, DataStore).
                log("Agent: failed outside the loop: ${e::class.simpleName}")
                val s = _uiState.value
                onStep(Step.Stopped(StopReason.Unreachable(e.aiError()), s.changes, s.steps, s.tokens))
            }
        }
    }

    private fun onStep(step: Step) = _uiState.update { s ->
        when (step) {
            is Step.Progress -> s.copy(steps = step.steps, tokens = step.tokens, retrying = null)
            is Step.Calling -> s.copy(rows = s.rows + TimelineRow.Calling(nextId++, step.tool, step.args))
            is Step.Result -> s.copy(rows = s.rows + TimelineRow.Done(nextId++, step.step))
            is Step.Answer -> s.copy(
                running = false,
                retrying = null,
                end = GoalEnd(step.text, null, step.changes, step.steps, step.tokens),
            )
            is Step.Stopped -> s.copy(
                running = false,
                retrying = null,
                end = GoalEnd(null, step.why, step.changes, step.steps, step.tokens),
            )
        }
    }

    /**
     * Cancels the job, then waits for it: an approved tool still writing finishes first (NonCancellable)
     * and its change is recorded, so the end card is built only after that. Until then [GoalsUiState.running]
     * stays true, so a new goal can't start and get the late change.
     */
    fun stop() {
        val running = job ?: return
        if (!running.isActive) return
        running.cancel()
        viewModelScope.launch {
            running.join()
            _uiState.update { s ->
                if (s.end != null) s
                else s.copy(running = false, retrying = null, end = GoalEnd(null, StopReason.ByUser, s.changes, s.steps, s.tokens))
            }
        }
    }

    fun answer(allow: Boolean) {
        gate.pending.value?.answer?.complete(allow)
    }

    fun onNotificationPermission(granted: Boolean) {
        if (!granted) _uiState.update { it.copy(notificationsOff = true) }
    }

    private companion object {
        const val DRAFT_KEY = "goal_draft"
    }
}

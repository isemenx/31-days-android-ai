package com.isem.thirtyonedaysofandroidai.presentation.yaad

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.isem.thirtyonedaysofandroidai.domain.AiError
import com.isem.thirtyonedaysofandroidai.domain.ApprovalGate
import com.isem.thirtyonedaysofandroidai.domain.Assistant
import com.isem.thirtyonedaysofandroidai.domain.Connectivity
import com.isem.thirtyonedaysofandroidai.domain.IndexScheduler
import com.isem.thirtyonedaysofandroidai.domain.TextEmbedder
import com.isem.thirtyonedaysofandroidai.domain.ToolChatFactory
import com.isem.thirtyonedaysofandroidai.domain.ToolRunner
import com.isem.thirtyonedaysofandroidai.domain.ToolStep
import com.isem.thirtyonedaysofandroidai.domain.YaadTool
import com.isem.thirtyonedaysofandroidai.domain.aiError
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDateTime

/** One line of the chat, oldest first. */
sealed interface ChatItem {
    val id: Int

    data class User(override val id: Int, val text: String) : ChatItem

    /** A small grey line for what ran: "Searched notes", "Added a task". */
    data class Step(override val id: Int, val step: ToolStep) : ChatItem

    /** The model's answer. [wantsAnotherTool]: it asked for a second round, which is Day 20. */
    data class Reply(override val id: Int, val text: String, val wantsAnotherTool: Boolean = false) : ChatItem

    /** The user said no to notifications, so reminders won't show. */
    data class NotificationsOff(override val id: Int) : ChatItem
}

/** What the Allow card shows. [tool] tells the screen when to ask for the notification permission. */
data class PendingApproval(val tool: String, val text: String)

data class AssistantUiState(
    val draft: String = "",
    val items: List<ChatItem> = emptyList(),
    val working: Boolean = false,
    /** withRetry is waiting before the next try. */
    val retrying: AiError? = null,
    /** The last message failed; it is back in the field and Try again sends it. */
    val error: AiError? = null,
    /** A tool is waiting for Allow or Don't allow. */
    val pending: PendingApproval? = null,
) {
    val canSend: Boolean get() = draft.isNotBlank() && !working
}

/**
 * Day 19, the Assistant: one message is one round of [Assistant] (the course's askOnce). The gate and the
 * runner live here, so rotation keeps a request that waits for Allow; leaving the screen cancels it, and
 * the tool never runs.
 */
class AssistantViewModel(
    tools: List<YaadTool>,
    chats: ToolChatFactory,
    connectivity: Connectivity,
    private val embedder: TextEmbedder,
    private val scheduler: IndexScheduler,
    now: () -> LocalDateTime = LocalDateTime::now,
    log: (String) -> Unit = {},
    logArgs: Boolean = false,
) : ViewModel() {

    private val gate = ApprovalGate()
    private val runner = ToolRunner(tools, approve = gate::ask, log = log)
    private val assistant = Assistant(chats, runner, connectivity, now, log, logArgs)

    private val _uiState = MutableStateFlow(AssistantUiState())
    val uiState: StateFlow<AssistantUiState> = _uiState.asStateFlow()

    private var job: Job? = null
    private var nextId = 1

    init {
        viewModelScope.launch {
            gate.pending.collect { request ->
                _uiState.update { it.copy(pending = request?.let { r -> PendingApproval(r.tool, r.text) }) }
            }
        }
        // Notes saved before the index existed become searchable, as on Ask and Search.
        if (embedder.isAvailable) scheduler.indexSoon()
    }

    fun onDraft(text: String) = _uiState.update { it.copy(draft = text) }

    /** An example chip: its request goes straight in. */
    fun sendExample(text: String) {
        _uiState.update { it.copy(draft = text) }
        send()
    }

    fun retry() = send()

    fun send() {
        val state = _uiState.value
        if (!state.canSend || job?.isActive == true) return
        val message = state.draft.trim()
        val sent = ChatItem.User(nextId++, message)
        _uiState.update { it.copy(draft = "", items = it.items + sent, working = true, error = null, retrying = null) }
        job = viewModelScope.launch {
            try {
                val reply = assistant.ask(
                    message,
                    onStep = { step -> _uiState.update { it.copy(items = it.items + ChatItem.Step(nextId++, step), retrying = null) } },
                    onRetry = { error -> _uiState.update { it.copy(retrying = error) } },
                )
                _uiState.update {
                    it.copy(
                        items = it.items + ChatItem.Reply(nextId++, reply.text, reply.wantsAnotherTool),
                        working = false,
                        retrying = null,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // The message goes back into the field, unless something new was typed meanwhile. Its bubble
                // goes too when nothing ran, so Try again doesn't show it twice; a tool that ran stays visible.
                _uiState.update {
                    val ranNothing = it.items.lastOrNull() == sent
                    it.copy(
                        draft = it.draft.ifBlank { message },
                        items = if (ranNothing) it.items - sent else it.items,
                        working = false,
                        retrying = null,
                        error = e.aiError(),
                    )
                }
            }
        }
    }

    /** Allow or Don't allow on the card. */
    fun answer(allow: Boolean) {
        gate.pending.value?.answer?.complete(allow)
    }

    /** The answer to the notification permission, asked when a reminder is first allowed. */
    fun onNotificationPermission(granted: Boolean) {
        if (granted) return
        _uiState.update { s ->
            if (s.items.lastOrNull() is ChatItem.NotificationsOff) s
            else s.copy(items = s.items + ChatItem.NotificationsOff(nextId++))
        }
    }
}

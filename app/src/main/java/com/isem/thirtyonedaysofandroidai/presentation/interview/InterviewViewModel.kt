package com.isem.thirtyonedaysofandroidai.presentation.interview

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.isem.thirtyonedaysofandroidai.domain.AiError
import com.isem.thirtyonedaysofandroidai.domain.Connectivity
import com.isem.thirtyonedaysofandroidai.domain.INTERVIEW_QUESTIONS
import com.isem.thirtyonedaysofandroidai.domain.InterviewChat
import com.isem.thirtyonedaysofandroidai.domain.InterviewChatFactory
import com.isem.thirtyonedaysofandroidai.domain.Memory
import com.isem.thirtyonedaysofandroidai.domain.READY_MESSAGE
import com.isem.thirtyonedaysofandroidai.domain.Reply
import com.isem.thirtyonedaysofandroidai.domain.aiError
import com.isem.thirtyonedaysofandroidai.domain.answerMessage
import com.isem.thirtyonedaysofandroidai.domain.parseScorecard
import com.isem.thirtyonedaysofandroidai.domain.withRetry
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.random.Random

/**
 * Mock Interviewer (Day 5). The interview runs with the full history; the last answer is asked
 * twice, with full memory and with the last 3 turns, to compare the two scorecards. The state
 * lives here, so the interview survives a rotation.
 */
class InterviewViewModel(
    private val chatFactory: InterviewChatFactory,
    private val connectivity: Connectivity,
    private val random: Random = Random.Default,
) : ViewModel() {

    private val _uiState = MutableStateFlow(InterviewUiState())
    val uiState: StateFlow<InterviewUiState> = _uiState.asStateFlow()

    private var chat: InterviewChat? = null
    private var job: Job? = null

    fun setTopic(topic: Topic) = _uiState.update { it.copy(topic = topic) }

    fun setLevel(level: Level) = _uiState.update { it.copy(level = level) }

    fun setDraft(draft: String) = _uiState.update { it.copy(draft = draft) }

    /** Creates the model and the chat for the chosen topic and level, then asks for question 1. */
    fun start() {
        val state = _uiState.value
        chat = chatFactory.create(state.topic.label, state.level.label)
        _uiState.value = InterviewUiState(step = InterviewStep.Chat, topic = state.topic, level = state.level)
        askNext(READY_MESSAGE)
    }

    /** Sends the draft as the next answer. The app counts the answers, never the model. */
    fun submit() {
        val state = _uiState.value
        val answer = state.draft.trim()
        if (!state.canSend || answer.isEmpty() || state.step != InterviewStep.Chat) return
        val number = state.answered + 1
        // The answer moves from the box into the chat; an error puts it back (see request()).
        _uiState.update {
            it.copy(messages = it.messages + ChatMessage(fromInterviewer = false, text = answer), draft = "")
        }
        val message = answerMessage(number, answer)
        if (number == INTERVIEW_QUESTIONS) finish(message) else askNext(message, answered = true)
    }

    /** Repeats the request that failed: question 1, an answer, or the final pair. */
    fun retry() {
        val state = _uiState.value
        if (state.error == null || state.isWaiting) return
        _uiState.update { it.copy(error = null) }
        if (state.messages.isEmpty()) {
            askNext(READY_MESSAGE)
        } else {
            // The error moved the answer back into the draft; submit() sends it again.
            submit()
        }
    }

    fun newInterview() {
        job?.cancel()
        chat = null
        val state = _uiState.value
        _uiState.value = InterviewUiState(topic = state.topic, level = state.level)
    }

    private fun askNext(message: String, answered: Boolean = false) {
        val chat = chat ?: return
        request {
            val reply = ask(chat, message, Memory.FULL)
            val question = reply.text.withoutAnswerLabel()
            if (question.isBlank()) {
                // The tokens were spent, so the meter counts the request; then it fails like any error.
                _uiState.update { it.copy(requests = it.requests + reply.usage) }
                throw EmptyReplyException()
            }
            // Only a successful reply goes into the history, so a failed request can't damage it.
            chat.remember(message, reply)
            _uiState.update {
                it.copy(
                    messages = it.messages + ChatMessage(fromInterviewer = true, text = question),
                    answered = if (answered) it.answered + 1 else it.answered,
                    requests = it.requests + reply.usage,
                )
            }
        }
    }

    /** Answer 5: the same message with full memory and with the last 3 turns. Neither is remembered. */
    private fun finish(message: String) {
        val chat = chat ?: return
        request {
            val full = ask(chat, message, Memory.FULL)
            _uiState.update { it.copy(requests = it.requests + full.usage) }
            if (full.text.isBlank()) throw EmptyReplyException()
            val short = ask(chat, message, Memory.LAST_3)
            if (short.text.isBlank()) {
                _uiState.update { it.copy(requests = it.requests + short.usage) }
                throw EmptyReplyException()
            }
            _uiState.update {
                it.copy(
                    step = InterviewStep.Scorecard,
                    answered = INTERVIEW_QUESTIONS,
                    requests = it.requests + short.usage,
                    full = full.toReport(),
                    short = short.toReport(),
                )
            }
        }
    }

    /** One model request; temporary errors are tried again by themselves (up to 3 tries). */
    private suspend fun ask(chat: InterviewChat, message: String, memory: Memory): Reply =
        withRetry(random = random, onRetry = { error -> _uiState.update { it.copy(retrying = error) } }) {
            chat.ask(message, memory)
        }.also { _uiState.update { it.copy(retrying = null) } }

    /** Runs one step with Send disabled. On an error, the unsent answer goes back into the answer box. */
    private fun request(block: suspend () -> Unit) {
        val messagesBefore = _uiState.value.messages
        val pendingAnswer = messagesBefore.lastOrNull()?.takeIf { !it.fromInterviewer }
        // Offline fails at once, without calling the model.
        if (!connectivity.isOnline()) {
            fail(InterviewError.Ai(AiError.OFFLINE), pendingAnswer)
            return
        }
        _uiState.update { it.copy(isWaiting = true, error = null) }
        job = viewModelScope.launch {
            try {
                block()
                _uiState.update { it.copy(isWaiting = false) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                fail(if (e is EmptyReplyException) InterviewError.EmptyReply else InterviewError.Ai(e.aiError()), pendingAnswer)
            }
        }
    }

    private fun fail(error: InterviewError, pendingAnswer: ChatMessage?) = _uiState.update {
        it.copy(
            isWaiting = false,
            retrying = null,
            error = error,
            messages = if (pendingAnswer != null) it.messages.dropLast(1) else it.messages,
            draft = pendingAnswer?.text ?: it.draft,
        )
    }

    private fun Reply.toReport() = FinalReport(reply = text.trim(), scorecard = parseScorecard(text), usage = usage)
}

/** The model answered with no text (or only a copied label). Becomes [InterviewError.EmptyReply], with Retry. */
private class EmptyReplyException : Exception()

// The model sometimes copies the app's label and starts a question with "Answer 3 of 5:", either
// at the top or after a line of feedback. Only a label at the start of a line is removed.
private val answerLabel = Regex(
    """^[ \t]*\**Answer \d+ of \d+:\**[ \t]*""",
    setOf(RegexOption.IGNORE_CASE, RegexOption.MULTILINE),
)

/** The question as shown in the chat, without a copied "Answer N of 5:" label. */
internal fun String.withoutAnswerLabel(): String = replace(answerLabel, "").trim()

/** How the topic and level are written in the system instruction. */
private val Topic.label: String
    get() = name.lowercase().replaceFirstChar { it.uppercase() }

private val Level.label: String
    get() = name.lowercase().replaceFirstChar { it.uppercase() }

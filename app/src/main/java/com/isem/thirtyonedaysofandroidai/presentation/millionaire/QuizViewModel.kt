package com.isem.thirtyonedaysofandroidai.presentation.millionaire

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.isem.thirtyonedaysofandroidai.domain.AiError
import com.isem.thirtyonedaysofandroidai.domain.Connectivity
import com.isem.thirtyonedaysofandroidai.domain.HintClient
import com.isem.thirtyonedaysofandroidai.domain.QuizSource
import com.isem.thirtyonedaysofandroidai.domain.aiError
import com.isem.thirtyonedaysofandroidai.domain.fiftyFifty
import com.isem.thirtyonedaysofandroidai.domain.newGame
import com.isem.thirtyonedaysofandroidai.domain.revealedBy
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
 * AI Millionaire (Day 6). Holds the whole game, so it survives rotation. [random] drives the
 * option shuffle and 50:50; [log] gets the "Valid: x of y" line from every newGame() try.
 */
class QuizViewModel(
    private val source: QuizSource,
    private val hints: HintClient,
    private val connectivity: Connectivity,
    private val random: Random = Random.Default,
    private val log: (String) -> Unit = {},
) : ViewModel() {

    private val _uiState = MutableStateFlow(MillionaireUiState())
    val uiState: StateFlow<MillionaireUiState> = _uiState.asStateFlow()

    private var gameJob: Job? = null
    private var hintJob: Job? = null

    fun selectTopic(topic: String) {
        _uiState.update { it.copy(selectedTopic = topic, customTopic = "", error = null) }
    }

    /** Typing a topic of your own clears the chip. */
    fun setCustomTopic(text: String) {
        _uiState.update {
            it.copy(customTopic = text, selectedTopic = if (text.isBlank()) it.selectedTopic else null, error = null)
        }
    }

    fun start() = start(_uiState.value.chosenTopic)

    /** Retry after a failed start: the topic on screen now, or the one that failed. */
    fun retry() = start(_uiState.value.chosenTopic.ifBlank { _uiState.value.topic })

    private fun start(topic: String) {
        if (topic.isBlank() || _uiState.value.isLoading) return
        // Offline fails at once, without calling the model.
        if (!connectivity.isOnline()) {
            _uiState.update { it.copy(error = QuizError.Ai(AiError.OFFLINE), topic = topic) }
            return
        }
        _uiState.update { it.copy(isLoading = true, error = null, topic = topic) }
        gameJob = viewModelScope.launch {
            try {
                // Each request is tried again on a temporary error; newGame's own second try is for failed checks.
                val safeSource = QuizSource { t ->
                    withRetry(random = random, onRetry = ::showRetry) { source.questions(t) }
                        .also { _uiState.update { it.copy(retrying = null) } }
                }
                val questions = newGame(topic, safeSource, random, log)
                _uiState.update {
                    if (questions == null) {
                        it.copy(isLoading = false, retrying = null, error = QuizError.FailedChecks)
                    } else {
                        MillionaireUiState(
                            step = MillionaireStep.Playing,
                            selectedTopic = it.selectedTopic,
                            customTopic = it.customTopic,
                            topic = topic,
                            questions = questions,
                            reports = it.reports,
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(isLoading = false, retrying = null, error = QuizError.Ai(e.aiError())) }
            }
        }
    }

    /** Locks in an option. The screen colours it; [next] moves on. */
    fun answer(index: Int) {
        val state = _uiState.value
        val question = state.current ?: return
        if (state.step != MillionaireStep.Playing || state.isAnswered) return
        if (index !in question.options.indices || index in state.hidden) return
        hintJob?.cancel()
        _uiState.update { it.copy(picked = index, isHintLoading = false, retrying = null) }
    }

    /** After an answer: up the ladder if right (the 10th wins it all), or the Result if wrong. */
    fun next() {
        val state = _uiState.value
        val question = state.current ?: return
        if (!state.isAnswered) return
        _uiState.update {
            when {
                !state.isRight -> it.copy(step = MillionaireStep.Result(state.index, question))
                state.index == state.questions.lastIndex -> it.copy(step = MillionaireStep.Result(state.questions.size, null))
                else -> it.copy(
                    index = state.index + 1,
                    picked = null,
                    hidden = emptySet(),
                    hint = null,
                    hintError = null,
                )
            }
        }
    }

    /** 50:50: hides two wrong options. Once per game. */
    fun fiftyFifty() {
        val state = _uiState.value
        val question = state.current ?: return
        if (state.fiftyFiftyUsed || state.isAnswered) return
        _uiState.update { it.copy(hidden = question.fiftyFifty(random), fiftyFiftyUsed = true) }
    }

    /** Ask the AI: a one-line hint. Once per game; a failed request can be tried again. */
    fun askAi() {
        val state = _uiState.value
        val question = state.current ?: return
        if (state.askAiUsed || state.isHintLoading || state.isAnswered) return
        if (!connectivity.isOnline()) {
            _uiState.update { it.copy(hintError = QuizError.Ai(AiError.OFFLINE)) }
            return
        }
        _uiState.update { it.copy(isHintLoading = true, hintError = null) }
        val visible = question.options.indices.filterNot { it in state.hidden }
        hintJob = viewModelScope.launch {
            try {
                val hint = withRetry(random = random, onRetry = ::showRetry) { hints.hint(question, visible) }
                _uiState.update {
                    if (hint.isBlank()) {
                        it.copy(isHintLoading = false, retrying = null, hintError = QuizError.Failure("The AI sent an empty hint."))
                    } else if (question.revealedBy(hint)) {
                        // The instruction says not to, but the model sometimes does: check it in code.
                        it.copy(isHintLoading = false, retrying = null, hintError = QuizError.Failure("The hint gave the answer away."))
                    } else {
                        it.copy(isHintLoading = false, retrying = null, hint = hint, askAiUsed = true)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(isHintLoading = false, retrying = null, hintError = QuizError.Ai(e.aiError())) }
            }
        }
    }

    private fun showRetry(error: AiError) = _uiState.update { it.copy(retrying = error) }

    /** Report a wrong answer: keeps the question and the topic in memory, once per question. */
    fun report() {
        val state = _uiState.value
        val question = state.current ?: return
        if (state.isCurrentReported) return
        _uiState.update { it.copy(reports = it.reports + Report(question, state.topic)) }
    }

    /** Back to the Topic screen, keeping the chosen topic and the reports. */
    fun playAgain() {
        gameJob?.cancel()
        hintJob?.cancel()
        _uiState.update {
            MillionaireUiState(selectedTopic = it.selectedTopic, customTopic = it.customTopic, reports = it.reports)
        }
    }
}

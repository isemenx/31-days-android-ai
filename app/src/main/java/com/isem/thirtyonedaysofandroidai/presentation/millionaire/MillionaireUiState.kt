package com.isem.thirtyonedaysofandroidai.presentation.millionaire

import com.isem.thirtyonedaysofandroidai.domain.AiError
import com.isem.thirtyonedaysofandroidai.domain.Question
import com.isem.thirtyonedaysofandroidai.domain.prizeAfter
import com.isem.thirtyonedaysofandroidai.domain.prizes

/** Which AI Millionaire screen is showing. */
sealed interface MillionaireStep {
    data object Topic : MillionaireStep
    /** Screen 2: a question with its options and lifelines. */
    data object Playing : MillionaireStep

    /**
     * The game is over after [correct] right answers. [missed] is the question the player got
     * wrong, or null if they won it all.
     */
    data class Result(val correct: Int, val missed: Question?) : MillionaireStep {
        val prize: String get() = prizeAfter(correct)
    }
}

/** Why a game or a hint failed. The screen turns it into text from strings.xml. */
sealed interface QuizError {
    /** newGame() returned null: too few questions passed the checks, twice. */
    data object FailedChecks : QuizError

    /** The request failed (offline, busy, blocked…); the screen shows the course's text for [error]. */
    data class Ai(val error: AiError) : QuizError

    /** A hint that can't be shown (empty, or it gave the answer away). */
    data class Failure(val message: String) : QuizError
}

/** A question the player reported as wrong, kept in memory. */
data class Report(val question: Question, val topic: String)

data class MillionaireUiState(
    val step: MillionaireStep = MillionaireStep.Topic,
    /** The chip the player picked, or null when they type their own topic. */
    val selectedTopic: String? = null,
    val customTopic: String = "",
    val isLoading: Boolean = false,
    /** Set while a temporary error waits for the next try ("Trying again…"), for the game or a hint. */
    val retrying: AiError? = null,
    val error: QuizError? = null,
    /** The topic of the game in progress (or the last one). */
    val topic: String = "",
    val questions: List<Question> = emptyList(),
    val index: Int = 0,
    /** The option the player tapped on this question, or null before they answer. */
    val picked: Int? = null,
    /** Options hidden by 50:50 on this question. */
    val hidden: Set<Int> = emptySet(),
    val fiftyFiftyUsed: Boolean = false,
    val askAiUsed: Boolean = false,
    val hint: String? = null,
    val isHintLoading: Boolean = false,
    val hintError: QuizError? = null,
    val reports: List<Report> = emptyList(),
) {
    /** The topic Start sends: the typed one wins over a chip. */
    val chosenTopic: String get() = customTopic.trim().ifEmpty { selectedTopic.orEmpty() }

    val current: Question? get() = questions.getOrNull(index)

    /** "Question 7 for €50,000". */
    val prizeAtStake: String get() = prizes[index.coerceIn(prizes.indices)]

    val isAnswered: Boolean get() = picked != null

    val isRight: Boolean get() = picked != null && picked == current?.answer

    /** Right answers so far, counting this one once it is answered. */
    val correctCount: Int get() = index + if (isRight) 1 else 0

    val prizeSoFar: String get() = prizeAfter(correctCount)

    /** The thank-you shows while the current question is the last one reported. */
    val isCurrentReported: Boolean get() = current != null && reports.lastOrNull()?.question == current
}

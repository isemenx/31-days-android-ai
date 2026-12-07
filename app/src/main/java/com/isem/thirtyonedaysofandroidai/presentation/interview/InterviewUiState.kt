package com.isem.thirtyonedaysofandroidai.presentation.interview

import com.isem.thirtyonedaysofandroidai.domain.AiError
import com.isem.thirtyonedaysofandroidai.domain.INTERVIEW_QUESTIONS
import com.isem.thirtyonedaysofandroidai.domain.Scorecard
import com.isem.thirtyonedaysofandroidai.domain.Usage

/** Which of the three screens is shown. */
sealed interface InterviewStep {
    data object Setup : InterviewStep
    data object Chat : InterviewStep
    data object Scorecard : InterviewStep
}

enum class Topic { COMPOSE, COROUTINES, ARCHITECTURE, PERFORMANCE, TESTING }

enum class Level { JUNIOR, MID, SENIOR }

data class ChatMessage(val fromInterviewer: Boolean, val text: String)

/** One final request: its reply, the parsed scorecard (null if the format was off) and its cost. */
data class FinalReport(val reply: String, val scorecard: Scorecard?, val usage: Usage)

/** Why the last request failed. The screen turns it into text. */
sealed interface InterviewError {
    /** The request failed (offline, busy, blocked…); the screen shows the course's text for [error]. */
    data class Ai(val error: AiError) : InterviewError

    /** The model answered with no text, or only a copied "Answer N of 5:" label. */
    data object EmptyReply : InterviewError
}

data class InterviewUiState(
    val step: InterviewStep = InterviewStep.Setup,
    val topic: Topic = Topic.COMPOSE,
    val level: Level = Level.MID,
    val messages: List<ChatMessage> = emptyList(),
    /** Answers the interviewer has already replied to. */
    val answered: Int = 0,
    /** The answer being typed. Kept on an error, so Retry can send it again. */
    val draft: String = "",
    val isWaiting: Boolean = false,
    /** Set while a temporary error waits for the next try ("Trying again…"). */
    val retrying: AiError? = null,
    val error: InterviewError? = null,
    /** One entry per request, in order; drives the token meter. */
    val requests: List<Usage> = emptyList(),
    /** The scorecard written with the full history. */
    val full: FinalReport? = null,
    /** The scorecard written with only the last 3 turns. */
    val short: FinalReport? = null,
) {
    /** The question on screen, 1–5. */
    val questionNumber: Int get() = (answered + 1).coerceAtMost(INTERVIEW_QUESTIONS)
    val totalTokens: Int get() = requests.sumOf { it.tokens }
    val totalUsd: Double get() = requests.sumOf { it.usd }
    val canSend: Boolean get() = !isWaiting && draft.isNotBlank() && error == null
}

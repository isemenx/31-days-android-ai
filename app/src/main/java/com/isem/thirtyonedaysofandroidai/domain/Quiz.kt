package com.isem.thirtyonedaysofandroidai.domain

import kotlin.random.Random

// Day 6 "Reliable output", from the course: the checks that run on every question the model
// writes. Random is a parameter so tests can pin the shuffles; the app passes Random.Default.

data class Question(
    val question: String,
    val options: List<String>,
    val answer: Int,
    val explanation: String,
    val level: String,
)

/** Questions per game, and the steps on the prize ladder. */
const val QUESTIONS_PER_GAME = 10

fun Question.isValid(): Boolean =
    question.isNotBlank() &&
        options.size == 4 &&
        options.map { it.trim().lowercase() }.distinct().size == 4 &&
        answer in 0..3

/** Shuffles the options so the answer position is truly random, not the model's favourite. */
fun Question.shuffled(random: Random = Random.Default): Question {
    val order = options.indices.shuffled(random)
    return copy(options = order.map { options[it] }, answer = order.indexOf(answer))
}

/** The two wrong options that 50:50 hides. */
fun Question.fiftyFifty(random: Random = Random.Default): Set<Int> =
    (options.indices - answer).shuffled(random).take(2).toSet()

/** Writes the questions for a topic. An empty list means the reply couldn't be read. */
fun interface QuizSource {
    suspend fun questions(topic: String): List<Question>
}

/**
 * Asks [source] for questions, drops the ones that break the rules and shuffles the rest.
 * Asks once more if fewer than [QUESTIONS_PER_GAME] survive; returns null if both tries fail.
 */
suspend fun newGame(
    topic: String,
    source: QuizSource,
    random: Random = Random.Default,
    log: (String) -> Unit = {},
): List<Question>? {
    repeat(2) {
        val all = source.questions(topic)
        val good = all.filter { it.isValid() }
        log("Valid: ${good.size} of ${all.size}")
        log("Answers before shuffle: ${all.answerPositions()}")
        if (good.size >= QUESTIONS_PER_GAME) return good.take(QUESTIONS_PER_GAME).map { it.shuffled(random) }
    }
    return null
}

/**
 * Where the model put the right answer, before [shuffled] moves it: "A=5 B=4 C=2 D=1".
 * Answers outside 0..3 aren't counted. Measures how biased the model's positions are.
 */
fun List<Question>.answerPositions(): String =
    "ABCD".mapIndexed { i, letter -> "$letter=${count { it.answer == i }}" }.joinToString(" ")

val prizes = listOf(
    "€100", "€200", "€500", "€1,000", "€5,000",
    "€10,000", "€50,000", "€100,000", "€500,000", "€1,000,000",
)

/** What the player takes home after [correct] right answers: the last prize reached, or €0. */
fun prizeAfter(correct: Int): String = if (correct <= 0) "€0" else prizes[correct.coerceAtMost(prizes.size) - 1]

/**
 * True if [hint] quotes the right option word for word (ignoring case), so it can't be shown.
 * Only whole words count: an answer of "12" isn't revealed by "1200".
 */
fun Question.revealedBy(hint: String): Boolean {
    val answerText = options[answer].trim()
    if (answerText.isEmpty()) return false
    val pattern = Regex("(?<![\\p{L}\\p{N}])" + Regex.escape(answerText) + "(?![\\p{L}\\p{N}])", RegexOption.IGNORE_CASE)
    return pattern.containsMatchIn(hint)
}

/** A one-line hint for the "Ask the AI" lifeline. */
fun interface HintClient {
    suspend fun hint(question: Question, visibleOptions: List<Int>): String
}

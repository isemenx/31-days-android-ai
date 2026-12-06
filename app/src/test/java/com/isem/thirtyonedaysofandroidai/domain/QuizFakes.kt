package com.isem.thirtyonedaysofandroidai.domain

import kotlinx.coroutines.CompletableDeferred

/** A valid question whose right option is "Right n". */
fun sampleQuestion(n: Int = 1, answer: Int = 0): Question {
    val options = MutableList(4) { "Wrong $n.$it" }
    options[answer] = "Right $n"
    return Question(
        question = "Question $n?",
        options = options,
        answer = answer,
        explanation = "Because $n.",
        level = "easy",
    )
}

fun sampleQuestions(count: Int): List<Question> = List(count) { sampleQuestion(it + 1, answer = it % 4) }

/** Answers each request from [replies] in order (a Throwable is thrown); records the topics. */
class FakeQuizSource : QuizSource {
    val topics = mutableListOf<String>()
    val replies = ArrayDeque<Any>()

    /** When set, questions() suspends until it completes, so tests can look at the loading state. */
    var gate: CompletableDeferred<Unit>? = null

    override suspend fun questions(topic: String): List<Question> {
        topics += topic
        gate?.await()
        @Suppress("UNCHECKED_CAST")
        return when (val next = replies.removeFirstOrNull() ?: emptyList<Question>()) {
            is Throwable -> throw next
            else -> next as List<Question>
        }
    }
}

/** Answers with [replies] in order (a Throwable is thrown); records what it was asked. */
class FakeHintClient : HintClient {
    val asked = mutableListOf<Pair<Question, List<Int>>>()
    val replies = ArrayDeque<Any>()

    override suspend fun hint(question: Question, visibleOptions: List<Int>): String {
        asked += question to visibleOptions
        return when (val next = replies.removeFirstOrNull() ?: "Think about it.") {
            is Throwable -> throw next
            else -> next as String
        }
    }
}

package com.isem.thirtyonedaysofandroidai.domain

import kotlinx.coroutines.CompletableDeferred

/** Records every request and answers from [replies] in order; a Throwable in it is thrown instead. */
class FakeInterviewChat : InterviewChat {
    val asked = mutableListOf<Pair<String, Memory>>()
    val remembered = mutableListOf<Pair<String, Reply>>()
    val replies = ArrayDeque<Any>()

    /** When set, ask() suspends until it completes, so tests can look at the waiting state. */
    var gate: CompletableDeferred<Unit>? = null

    override suspend fun ask(message: String, memory: Memory): Reply {
        asked += message to memory
        gate?.await()
        return when (val next = replies.removeFirstOrNull() ?: Reply("Next question?", Usage(100, 10))) {
            is Throwable -> throw next
            else -> next as Reply
        }
    }

    override fun remember(message: String, reply: Reply) {
        remembered += message to reply
    }
}

package com.isem.thirtyonedaysofandroidai.domain

/** How much of the history the model sees on a request. */
enum class Memory { FULL, LAST_3 }

/** Token counts of one request. Output includes the model's thinking tokens. */
data class Usage(val input: Int, val output: Int) {
    val tokens: Int get() = input + output

    // gemini-3.5-flash-lite, paid tier, December 2026: $0.30 per 1M input tokens, $2.50 per
    // 1M output tokens. Check https://ai.google.dev/gemini-api/docs/pricing before relying on it.
    val usd: Double get() = (input * 0.30 + output * 2.50) / 1_000_000
}

/** One model reply: its text and what it cost. */
data class Reply(val text: String, val usage: Usage)

/** A chat whose history the app keeps, so it decides what the model sees on each request. */
interface InterviewChat {
    /** Sends [message] with the history that [memory] allows. Does not change the history. */
    suspend fun ask(message: String, memory: Memory): Reply

    /** Adds [message] and its [reply] (a value [ask] returned) to the history. */
    fun remember(message: String, reply: Reply)
}

fun interface InterviewChatFactory {
    fun create(topic: String, level: String): InterviewChat
}

const val INTERVIEW_QUESTIONS = 5
const val READY_MESSAGE = "I'm ready. Ask question 1."

/** The app counts the answers, never the model: "Answer 2 of 5: …". */
fun answerMessage(number: Int, answer: String): String =
    "Answer $number of $INTERVIEW_QUESTIONS: $answer"

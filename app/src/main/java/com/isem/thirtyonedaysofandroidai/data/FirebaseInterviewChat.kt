package com.isem.thirtyonedaysofandroidai.data

import com.google.firebase.ai.type.GenerateContentResponse
import com.isem.thirtyonedaysofandroidai.domain.InterviewChat
import com.isem.thirtyonedaysofandroidai.domain.Memory
import com.isem.thirtyonedaysofandroidai.domain.Reply
import java.util.IdentityHashMap

/** [InterviewChat] over the course's [Interview], which works with Firebase types. */
class FirebaseInterviewChat(private val interview: Interview) : InterviewChat {

    // The raw response behind each Reply handed out, so remember() stores the model's own
    // content. Keyed by identity: two replies can have the same text and usage.
    private val responses = IdentityHashMap<Reply, GenerateContentResponse>()

    override suspend fun ask(message: String, memory: Memory): Reply {
        val response = firebaseCall { interview.ask(message, memory) }
        val reply = Reply(text = response.text.orEmpty(), usage = response.usage())
        synchronized(responses) { responses[reply] = response }
        return reply
    }

    override fun remember(message: String, reply: Reply) {
        val response = synchronized(responses) {
            responses.remove(reply).also { responses.clear() }
        }
        requireNotNull(response) { "remember() needs a Reply that ask() returned" }
        interview.remember(message, response)
    }
}

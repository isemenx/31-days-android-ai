package com.isem.thirtyonedaysofandroidai.data

import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Day 5 step 2 "See the SDK remember": the chat object sends the earlier turns again with every
 * request, so the second reply can build on the first question. Calls Gemini through Firebase,
 * so it needs a network and a registered App Check debug token. Results go to logcat with the
 * tag ChatMemory. Run it by hand with `am instrument` (see CLAUDE.md), not connectedDebugAndroidTest.
 */
@RunWith(AndroidJUnit4::class)
class ChatMemoryDemo {

    @Test
    fun theChatRemembersTheFirstQuestion(): Unit = runBlocking {
        val model = modelFor(topic = "Compose", level = "Mid")
        val chat = model.startChat()

        val question = chat.sendMessage("I'm ready. Ask question 1.").text
        Log.i(TAG, "Question 1: $question")
        val followUp = chat.sendMessage("Answer 1 of 5: I'd use remember.").text
        Log.i(TAG, "Follow-up: $followUp")
        Log.i(TAG, "history.size = ${chat.history.size}")
        chat.history.forEachIndexed { index, content ->
            Log.i(TAG, "  [$index] ${content.role}")
        }

        // Two messages and two replies.
        assertEquals(4, chat.history.size)
    }

    private companion object {
        const val TAG = "ChatMemory"
    }
}

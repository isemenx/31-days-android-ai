package com.isem.thirtyonedaysofandroidai.domain

import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEqualTo
import assertk.assertions.isTrue
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import java.io.File

/** An [OnDeviceLlm] whose replies the test scripts. */
class FakeLlm : OnDeviceLlm {
    override var backend = "none"
    var loadMs = 3_420L
    var loadError: Throwable? = null
    var reply: (String) -> Flow<String> = { emptyFlow() }
    var loads = 0
    var newChats = 0
    val samplings = mutableListOf<Sampling>()
    var closed = false

    override suspend fun load(model: File): Long {
        loads++
        loadError?.let { throw it }
        backend = "GPU"
        return loadMs
    }

    override fun newChat(sampling: Sampling) {
        newChats++
        samplings += sampling
    }

    override fun send(text: String): Flow<String> = reply(text)

    override fun close() {
        closed = true
    }
}

class LocalChatTest {

    @Test
    fun `first token is the wait for the first piece and speed counts four characters a token after it`() = runTest {
        // sent at 0, first piece at 640, last clock read at 1_640: 80 characters = 20 tokens in 1 s.
        val clock = ArrayDeque(listOf(0L, 640L, 1_640L))
        val llm = FakeLlm().apply { reply = { flow { emit("a".repeat(40)); emit("b".repeat(40)) } } }
        val pieces = mutableListOf<String>()

        val stats = llm.sendMeasured("Hi", now = { clock.removeFirst() }) { pieces += it }

        assertThat(stats).isEqualTo(ReplyStats(firstTokenMs = 640, tokensPerSecond = 20.0))
        assertThat(pieces).containsExactly("a".repeat(40), "b".repeat(40))
        assertThat(clock.isEmpty()).isTrue()
    }

    @Test
    fun `a single piece decodes in at least one millisecond instead of dividing by zero`() = runTest {
        val clock = ArrayDeque(listOf(0L, 500L, 500L))
        val llm = FakeLlm().apply { reply = { flow { emit("abcd") } } }

        val stats = llm.sendMeasured("Hi", now = { clock.removeFirst() }) {}

        // 1 token in 0.001 s.
        assertThat(stats).isEqualTo(ReplyStats(firstTokenMs = 500, tokensPerSecond = 1_000.0))
    }

    @Test
    fun `a reply with no pieces has the whole wait as its first token and no speed`() = runTest {
        val clock = ArrayDeque(listOf(100L, 900L))
        val llm = FakeLlm()

        val stats = llm.sendMeasured("Hi", now = { clock.removeFirst() }) {}

        assertThat(stats).isEqualTo(ReplyStats(firstTokenMs = 800, tokensPerSecond = 0.0))
    }
}

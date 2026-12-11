package com.isem.thirtyonedaysofandroidai.domain

import assertk.assertFailure
import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isInstanceOf
import assertk.assertions.isNull
import assertk.assertions.isTrue
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import java.io.File

class BenchTest {

    private val model = ModelFile(File("/models/gemma3-1b-it-int4.litertlm"), 584_417_280)

    private fun bench(name: String, mb: Long, load: Long = 1_000, ram: Int = 500, passed: Int = 8, speed: Double = 10.0) =
        Bench(name, mb, load, ram, passed, 8, speed, "GPU")

    @Test
    fun `a probe passes only when the reply has every keyword, ignoring case`() {
        val json = Probe("Reply with only this JSON", listOf("\"ok\"", "true"))
        assertThat(json.passedBy("{\"OK\": TRUE}")).isTrue()
        assertThat(json.passedBy("{\"ok\": false}")).isFalse()
        assertThat(PROBES[7].passedBy("Diordna")).isTrue()
    }

    @Test
    fun `the course's eight probes, my two and the speed prompt`() {
        assertThat(PROBES.size).isEqualTo(10)
        assertThat(PROBES[7].question).isEqualTo("Spell the word Android backwards, letters only.")
        assertThat(PROBES[9].passedBy("Дякую")).isTrue()
        assertThat(PROBES.first().question).isEqualTo("What is the capital of Australia? One word.")
        assertThat(SPEED_PROMPT).isEqualTo("Explain in about 120 words how an Android app should handle a slow network.")
    }

    @Test
    fun `a model file is named without its extension and sized in MB of a million bytes`() {
        assertThat(model.name).isEqualTo("gemma3-1b-it-int4")
        assertThat(model.sizeMb).isEqualTo(584)
    }

    @Test
    fun `bench asks every probe in a fresh greedy chat, keeps the middle speed and closes the model`() = runTest {
        // Every reply is 40 characters = 10 tokens. The clock moves 1 s per read except in the speed
        // runs, which take 2 s, 0.5 s and 1 s after their first piece: 5, 20 and 10 tokens/s.
        val speedGaps = ArrayDeque(listOf(2_000L, 500L, 1_000L))
        var time = 0L
        var inSpeedRun = false
        val llm = FakeLlm().apply {
            loadMs = 2_800
            reply = { question ->
                inSpeedRun = question == SPEED_PROMPT
                flowOf(
                    when {
                        question.startsWith("What is the capital") -> "Canberra".padEnd(40)
                        question.startsWith("Spell") -> "Androidd".padEnd(40)
                        else -> "x".repeat(40)
                    },
                )
            }
        }
        val reads = ArrayDeque(listOf(1_000, 1_690))
        val steps = mutableListOf<BenchStep>()
        // sendMeasured reads the clock three times: sent, first piece, end.
        var readsInReply = 0
        val now = {
            readsInReply++
            if (inSpeedRun && readsInReply % 3 == 0) time += speedGaps.removeFirst() else time += 1
            time
        }
        val probes = PROBES.take(2) + PROBES.last()

        val result = llm.bench(model, probes, memoryMb = { reads.removeFirst() }, now = now) { steps += it }

        assertThat(result.name).isEqualTo("gemma3-1b-it-int4")
        assertThat(result.fileMb).isEqualTo(584)
        assertThat(result.loadMs).isEqualTo(2_800)
        assertThat(result.ramMb).isEqualTo(690)
        assertThat(result.backend).isEqualTo("GPU")
        assertThat(result.passed).isEqualTo(1)
        assertThat(result.total).isEqualTo(3)
        assertThat(result.answers.map { it.passed }).containsExactly(true, false, false)
        assertThat(result.answers.first().answer).isEqualTo("Canberra")
        assertThat(result.tokensPerSecond).isEqualTo(10.0)
        assertThat(llm.samplings).containsExactly(*Array(6) { Sampling.GREEDY })
        assertThat(steps).containsExactly(
            BenchStep.Loading,
            BenchStep.Probing(1, 3), BenchStep.Probing(2, 3), BenchStep.Probing(3, 3),
            BenchStep.Speed(1, 3), BenchStep.Speed(2, 3), BenchStep.Speed(3, 3),
        )
        assertThat(llm.closed).isTrue()
    }

    @Test
    fun `a model that fails to load is still closed`() = runTest {
        val llm = FakeLlm().apply { loadError = OutOfMemoryError("no room") }
        assertFailure { llm.bench(model, memoryMb = { 0 }, now = { 0 }) }.isInstanceOf(OutOfMemoryError::class)
        assertThat(llm.closed).isTrue()
        assertThat(llm.newChats).isEqualTo(0)
    }

    @Test
    fun `a reply that fails mid-bench closes the model too`() = runTest {
        val llm = FakeLlm().apply { reply = { flow { error("native error") } } }
        assertFailure { llm.bench(model, memoryMb = { 0 }, now = { 0 }) }.isInstanceOf(IllegalStateException::class)
        assertThat(llm.closed).isTrue()
    }

    @Test
    fun `the trade-off compares the smallest model with the largest`() {
        val small = bench("small", mb = 584, passed = 6)
        val big = bench("big", mb = 2_588)
        assertThat(tradeOff(listOf(big, small))).isEqualTo(SizeTradeOff("small", 6, 8, 23))
    }

    @Test
    fun `no trade-off with one model or none`() {
        assertThat(tradeOff(emptyList())).isNull()
        assertThat(tradeOff(listOf(bench("only", 584)))).isNull()
    }

    @Test
    fun `best values are the smallest file, load and memory and the most probes and speed`() {
        val small = bench("small", mb = 584, load = 1_800, ram = 700, passed = 6, speed = 31.4)
        val big = bench("big", mb = 2_588, load = 2_800, ram = 600, passed = 8, speed = 14.1)

        val best = bestOf(listOf(small, big))

        assertThat(best[BenchRow.FILE]).isEqualTo(setOf(0))
        assertThat(best[BenchRow.LOAD]).isEqualTo(setOf(0))
        assertThat(best[BenchRow.MEMORY]).isEqualTo(setOf(1))
        assertThat(best[BenchRow.PROBES]).isEqualTo(setOf(1))
        assertThat(best[BenchRow.SPEED]).isEqualTo(setOf(0))
    }

    @Test
    fun `ties are all best and a failed column is never best`() {
        val a = bench("a", mb = 584, passed = 8)
        val b = bench("b", mb = 2_588, passed = 8)

        val best = bestOf(listOf(null, a, b))

        assertThat(best[BenchRow.PROBES]).isEqualTo(setOf(1, 2))
        assertThat(best[BenchRow.FILE]).isEqualTo(setOf(1))
    }

    @Test
    fun `nothing is best with fewer than two finished models`() {
        assertThat(bestOf(listOf(bench("a", 584), null))).isEqualTo(emptyMap())
        assertThat(bestOf(emptyList())).isEqualTo(emptyMap())
    }

    @Test
    fun `the default chat samples like Day 10`() {
        val llm = FakeLlm()
        llm.newChat()
        assertThat(llm.samplings).containsExactly(Sampling.CHAT)
        assertThat(llm.samplings.filter { it == Sampling.GREEDY }).isEmpty()
    }
}

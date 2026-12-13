package com.isem.thirtyonedaysofandroidai.domain

import assertk.assertFailure
import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isInstanceOf
import assertk.assertions.isNull
import assertk.assertions.isTrue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import java.io.File
import java.io.IOException
import java.util.Locale

/** An engine whose replies, failures and lifecycle a test controls; [events] records the order of calls. */
class FakeEngine(
    override val name: String,
    override val where: Where = Where.CLOUD,
    private val events: MutableList<String> = mutableListOf(),
) : InferenceEngine {
    var prepareError: Throwable? = null
    var reply: (String) -> Flow<String> = { flowOf("x".repeat(40)) }
    var prepares = 0
    var generates = 0
    var closed = false

    override suspend fun prepare() {
        prepares++
        events += "$name prepare"
        prepareError?.let { throw it }
    }

    override fun generate(prompt: String): Flow<String> {
        generates++
        return reply(prompt)
    }

    override fun close() {
        closed = true
        events += "$name close"
    }
}

class HarnessTest {

    private fun clockOf(vararg times: Long): () -> Long {
        val queue = ArrayDeque(times.toList())
        return { queue.removeFirst() }
    }

    private val task = Task("short", "Hi")

    @Test
    fun `first token, total and speed after the first piece, characters over four`() = runTest {
        // start 0, first piece at 500, end 1_500: the 80 characters after the first piece are 20 tokens in 1 s.
        val engine = FakeEngine("Cloud").apply { reply = { flowOf("a".repeat(40), "b".repeat(80)) } }

        val result = measure(engine, task, now = clockOf(0, 500, 1_500), thermal = { 2 })

        assertThat(result).isEqualTo(
            RunResult(
                engine = "Cloud", task = "short", ttftMs = 500, totalMs = 1_500, tokensPerSecond = 20.0,
                outTokens = 30, error = null, thermal = 2,
            ),
        )
    }

    @Test
    fun `a first piece at clock zero still counts as the first token`() = runTest {
        val engine = FakeEngine("Cloud").apply { reply = { flowOf("abcd", "efgh") } }

        val result = measure(engine, task, now = clockOf(0, 0, 1_000), thermal = { 0 })

        assertThat(result.ttftMs).isEqualTo(0L)
        assertThat(result.tokensPerSecond).isEqualTo(1.0)
    }

    @Test
    fun `a reply with no pieces has no first token and no speed but is not an error`() = runTest {
        val engine = FakeEngine("Cloud").apply { reply = { emptyFlow() } }

        val result = measure(engine, task, now = clockOf(0, 300), thermal = { 0 })

        assertThat(result.ttftMs).isNull()
        assertThat(result.tokensPerSecond).isNull()
        assertThat(result.totalMs).isEqualTo(300L)
        assertThat(result.error).isNull()
    }

    @Test
    fun `an AI error is recorded by its kind, so airplane mode shows OFFLINE`() = runTest {
        val engine = FakeEngine("Cloud").apply { reply = { flow { throw AiException(AiError.OFFLINE) } } }

        val result = measure(engine, task, now = clockOf(0, 40), thermal = { 0 })

        assertThat(result.error).isEqualTo("OFFLINE")
        assertThat(result.ttftMs).isNull()
        assertThat(result.totalMs).isEqualTo(40L)
    }

    @Test
    fun `any other failure is recorded by its class name, keeping the first token it got`() = runTest {
        val engine = FakeEngine("Device").apply { reply = { flow { emit("abcd"); throw IOException("gone") } } }

        val result = measure(engine, task, now = clockOf(0, 100, 400), thermal = { 0 })

        assertThat(result.error).isEqualTo("IOException")
        assertThat(result.ttftMs).isEqualTo(100L)
    }

    @Test
    fun `a run that takes longer than the timeout becomes a timeout result`() = runTest {
        val engine = FakeEngine("Device").apply { reply = { flow { delay(61_000); emit("late") } } }

        val result = measure(engine, task, now = { testScheduler.currentTime }, thermal = { 0 })

        assertThat(result.error).isEqualTo("timeout")
        assertThat(result.totalMs).isEqualTo(RUN_TIMEOUT_MS)
    }

    @Test
    fun `a stopped harness stays stopped instead of recording a result`() = runTest {
        val engine = FakeEngine("Device").apply { reply = { flow { throw CancellationException("Stop") } } }

        assertFailure { measure(engine, task, now = { 0 }, thermal = { 0 }) }.isInstanceOf(CancellationException::class)
    }

    @Test
    fun `each engine prepares once, warms up once per task and is closed before the next one prepares`() = runTest {
        val events = mutableListOf<String>()
        val a = FakeEngine("A", Where.DEVICE, events)
        val b = FakeEngine("B", Where.CLOUD, events)
        var clock = 0L

        val reports = runHarness(listOf(a, b), runs = 2, now = { clock.also { clock += 10 } }, thermal = { 0 })

        assertThat(events).containsExactly("A prepare", "A close", "B prepare", "B close")
        assertThat(a.prepares).isEqualTo(1)
        // 3 tasks × (1 warm-up + 2 runs); only the measured runs are kept.
        assertThat(a.generates).isEqualTo(9)
        assertThat(reports.map { it.runs.size }).containsExactly(6, 6)
        assertThat(reports.first().runs.map { it.task }).containsExactly("short", "short", "summary", "summary", "json", "json")
        assertThat(reports.map { it.where }).containsExactly(Where.DEVICE, Where.CLOUD)
        assertThat(reports.first().prepareMs).isEqualTo(10L)
    }

    @Test
    fun `progress names the engine, the task and the run`() = runTest {
        val steps = mutableListOf<String>()

        runHarness(listOf(FakeEngine("Cloud")), runs = 2, tasks = listOf(task), now = { 0 }, thermal = { 0 }, onProgress = { steps += it })

        assertThat(steps).containsExactly(
            "Cloud · preparing", "Cloud · short · warm-up", "Cloud · short · run 1 of 2", "Cloud · short · run 2 of 2",
        )
    }

    @Test
    fun `an engine that fails to prepare gets a report with the error, is closed, and the next one still runs`() = runTest {
        val broken = FakeEngine("Device", Where.DEVICE).apply { prepareError = IllegalStateException("no GPU, no CPU") }
        val cloud = FakeEngine("Cloud")
        val handed = mutableListOf<EngineReport>()

        val reports = runHarness(listOf(broken, cloud), runs = 1, now = { 0 }, thermal = { 0 }, onReport = { handed += it })

        assertThat(reports.first().prepareError).isEqualTo("IllegalStateException")
        assertThat(reports.first().runs).isEmpty()
        assertThat(broken.generates).isEqualTo(0)
        assertThat(broken.closed).isTrue()
        assertThat(reports[1].runs.size).isEqualTo(3)
        assertThat(handed).isEqualTo(reports)
    }

    @Test
    fun `running out of memory while loading is a prepare error too`() = runTest {
        val broken = FakeEngine("Device", Where.DEVICE).apply { prepareError = OutOfMemoryError() }

        val reports = runHarness(listOf(broken), runs = 1, now = { 0 }, thermal = { 0 })

        assertThat(reports.single().prepareError).isEqualTo("OutOfMemoryError")
    }

    @Test
    fun `stopping mid-run closes the engine and hands over no report for it`() = runTest {
        val first = FakeEngine("Cloud")
        val second = FakeEngine("Device", Where.DEVICE).apply { reply = { flow { awaitCancellation() } } }
        val handed = mutableListOf<EngineReport>()

        val job = launch { runHarness(listOf(first, second), runs = 1, now = { 0 }, thermal = { 0 }, onReport = { handed += it }) }
        testScheduler.runCurrent()
        job.cancel()
        job.join()

        assertThat(second.closed).isTrue()
        assertThat(handed.map { it.engine }).containsExactly("Cloud")
    }

    @Test
    fun `the device engine starts a fresh greedy chat for every prompt and names its backend once loaded`() = runTest {
        val llm = FakeLlm().apply { reply = { flowOf("ok") } }
        val engine = DeviceEngine(llm, ModelFile(File("/m/gemma-4-E2B-it.litertlm"), 2_588_147_712))

        assertThat(engine.name).isEqualTo("Device · gemma-4-E2B-it")
        engine.prepare()
        engine.generate("one").collect {}
        engine.generate("two").collect {}
        engine.close()

        assertThat(engine.name).isEqualTo("Device · gemma-4-E2B-it (GPU)")
        assertThat(engine.where).isEqualTo(Where.DEVICE)
        assertThat(llm.loads).isEqualTo(1)
        assertThat(llm.samplings).containsExactly(Sampling.GREEDY, Sampling.GREEDY)
        assertThat(llm.closed).isTrue()
    }

    @Test
    fun `median and p90 follow the course's index rule, whatever the order`() {
        val five = listOf(500L, 100L, 400L, 200L, 300L)

        assertThat(five.pct(0.5)).isEqualTo(300L)
        // (5 - 1) × 0.9 = 3.6 rounds to 4: with five runs p90 is the worst one.
        assertThat(five.pct(0.9)).isEqualTo(500L)
        assertThat(listOf(7L).pct(0.9)).isEqualTo(7L)
        assertThat(emptyList<Long>().pct(0.5)).isNull()
    }

    private fun run(task: String, ttft: Long?, total: Long, tps: Double?, error: String? = null) =
        RunResult("E", task, ttft, total, tps, 10, error, 0)

    @Test
    fun `rows group by task, count errors and leave failed runs out of the medians`() {
        val report = EngineReport(
            "E", Where.CLOUD, 0,
            listOf(
                run("short", 100, 1_000, 10.0), run("short", 300, 3_000, 30.0), run("short", 200, 2_000, 20.0),
                run("short", null, 50, null, error = "OFFLINE"),
                run("json", null, 40, null, error = "OFFLINE"),
            ),
        )

        val rows = report.rows()

        assertThat(rows.first()).isEqualTo(
            HarnessRow("E", "short", ttftMedian = 200, ttftP90 = 300, tpsMedian = 20.0, totalMedian = 2_000, errors = 1, runs = 4),
        )
        assertThat(rows[1]).isEqualTo(
            HarnessRow("E", "json", ttftMedian = null, ttftP90 = null, tpsMedian = null, totalMedian = null, errors = 1, runs = 1),
        )
    }

    private fun row(ttft: Long?, tps: Double?, total: Long?) = HarnessRow("E", "short", ttft, ttft, tps, total, 0, 5)

    @Test
    fun `the best median is the soonest first token, the highest speed and the shortest total, ties all win`() {
        val best = bestMedians(listOf(row(400, 18.0, 2_000), row(1_100, 160.0, 1_300), row(400, null, null)))

        assertThat(best[HarnessColumn.FIRST_TOKEN]).isEqualTo(setOf(0, 2))
        assertThat(best[HarnessColumn.SPEED]).isEqualTo(setOf(1))
        assertThat(best[HarnessColumn.TOTAL]).isEqualTo(setOf(1))
    }

    @Test
    fun `nothing is best with fewer than two values to compare`() {
        val best = bestMedians(listOf(row(400, 18.0, 2_000), row(null, null, null)))

        assertThat(best.values.all { it.isEmpty() }).isTrue()
    }

    @Test
    fun `CSV has every run, empty cells for missing values and a dot in the speed in any language`() {
        val saved = Locale.getDefault()
        Locale.setDefault(Locale.forLanguageTag("uk-UA"))
        try {
            val csv = listOf(
                EngineReport(
                    "Cloud · m", Where.CLOUD, 0,
                    listOf(
                        RunResult("Cloud · m", "short", 1_100, 1_300, 160.25, 40, null, 1),
                        RunResult("Cloud · m", "json", null, 40, null, 0, "OFFLINE", 0),
                    ),
                ),
            ).toCsv()

            assertThat(csv.lines()).containsExactly(
                "engine,task,ttft_ms,total_ms,tokens_per_s,out_tokens,error,thermal",
                "Cloud · m,short,1100,1300,160.3,40,,1",
                "Cloud · m,json,,40,,0,OFFLINE,0",
            )
        } finally {
            Locale.setDefault(saved)
        }
    }

    @Test
    fun `the summary task carries the article of about three hundred words`() {
        val words = SUMMARY_ARTICLE.split(Regex("\\s+")).size

        assertThat(TASKS.map { it.name }).containsExactly("short", "summary", "json")
        assertThat(words in 250..350).isTrue()
    }
}

package com.isem.thirtyonedaysofandroidai.domain

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withTimeout
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Day 13: one harness that measures AI on the phone and AI in the cloud the same way. The course's
 * code with the phone's clock and thermal status injected, so the domain stays pure and every
 * number can be checked in a JVM test.
 */

enum class Where { DEVICE, CLOUD }

/** Everything else (the harness today, the router tomorrow) only knows this interface. */
interface InferenceEngine {
    val name: String
    val where: Where

    /** Loads a model, opens a connection… */
    suspend fun prepare()

    /** Pieces of the answer. */
    fun generate(prompt: String): Flow<String>

    fun close()
}

/**
 * The course's `DeviceEngine`: Day 10's model with a fresh greedy chat for every prompt (Day 11's
 * `newChat(sampling)`), so one run can't leak into the next. There is no reply limit on the
 * phone: LiteRT-LM only caps the whole context, so only the cloud stops at 512 tokens.
 */
class DeviceEngine(private val llm: OnDeviceLlm, private val model: ModelFile) : InferenceEngine {
    override val name: String
        get() = if (llm.backend == "none") "Device · ${model.name}" else "Device · ${model.name} (${llm.backend})"
    override val where = Where.DEVICE

    override suspend fun prepare() {
        llm.load(model.file)
    }

    override fun generate(prompt: String): Flow<String> {
        llm.newChat(Sampling.GREEDY)
        return llm.send(prompt)
    }

    override fun close() = llm.close()
}

data class Task(val name: String, val prompt: String)

/**
 * The first three paragraphs (≈ 290 words) of the article Day 9's summariser was measured on:
 * "On-device GenAI APIs as part of ML Kit help you easily build with Gemini Nano", Android
 * Developers Blog, May 2025.
 */
const val SUMMARY_ARTICLE = "We are excited to announce a set of on-device GenAI APIs, as part of ML Kit, to help you " +
    "integrate Gemini Nano in your Android apps. To start, we are releasing 4 new APIs: Summarization, to summarize " +
    "articles and conversations; Proofreading, to polish short text; Rewriting, to reword text in different styles; " +
    "and Image Description, to provide short description for images.\n" +
    "GenAI APIs are high level APIs that allow for easy integration, similar to existing ML Kit APIs. This means you " +
    "can expect quality results out of the box without extra effort for prompt engineering or fine tuning for " +
    "specific use cases. GenAI APIs run on-device and thus provide the following benefits: input, inference, and " +
    "output data is processed locally; functionality remains the same without reliable internet connection; and no " +
    "additional cost is incurred for each API call. To prevent misuse, we also added safety protection in various " +
    "layers, including base model training, safety-aware LoRA fine-tuning, input and output classifiers and safety " +
    "evaluations.\n" +
    "There are 4 main components that make up each of the GenAI APIs. Gemini Nano is the base model, as the " +
    "foundation shared by all APIs. Small API-specific LoRA adapter models are trained and deployed on top of the " +
    "base model to further improve the quality for each API. Optimized inference parameters (e.g. prompt, " +
    "temperature, topK, batch size) are tuned for each API to guide the model in returning the best results. An " +
    "evaluation pipeline ensures quality in various datasets and attributes. This pipeline consists of LLM raters, " +
    "statistical metrics and human raters. Together, these components make up the high-level GenAI APIs that " +
    "simplify the effort needed to integrate Gemini Nano in your Android app."

/** The course's three tasks; the summary uses Day 9's article, the app's own domain. */
val TASKS = listOf(
    Task("short", "In one sentence, what does a ViewModel do in Android?"),
    Task("summary", "Summarise in three bullets: $SUMMARY_ARTICLE"),
    Task(
        "json",
        "Reply with only JSON with keys name, city, date: " +
            "'Priya flies to Pune on 14 March.'",
    ),
)

/** A run gives up after this long; the cloud's own request timeout is 30 s (Day 7's `safeModel`). */
const val RUN_TIMEOUT_MS = 60_000L

data class RunResult(
    val engine: String,
    val task: String,
    val ttftMs: Long?,
    val totalMs: Long,
    val tokensPerSecond: Double?,
    val outTokens: Int,
    val error: String?,
    val thermal: Int,
)

/**
 * The course's `measure()`: times one run of any engine. [now] is `SystemClock.elapsedRealtime`,
 * which never jumps when the phone's time changes; [thermal] is `PowerManager.currentThermalStatus`.
 * Decode speed skips the first piece, because the cloud's first piece can hold many tokens. A
 * timeout or an error becomes a result, not a crash; a cancelled harness stays cancelled. An
 * [AiException] (Day 7) is recorded by its kind, e.g. OFFLINE in airplane mode.
 */
suspend fun measure(
    engine: InferenceEngine,
    task: Task,
    now: () -> Long,
    thermal: () -> Int,
    timeoutMs: Long = RUN_TIMEOUT_MS,
): RunResult {
    val start = now()
    var first = 0L
    var gotFirst = false
    var chars = 0
    var firstChars = 0
    val error = try {
        withTimeout(timeoutMs) {
            engine.generate(task.prompt).collect { piece ->
                if (!gotFirst) {
                    gotFirst = true
                    first = now()
                    firstChars = piece.length
                }
                chars += piece.length
            }
        }
        null
    } catch (e: TimeoutCancellationException) {
        "timeout"
    } catch (e: CancellationException) {
        throw e // the harness was stopped: don't record it
    } catch (e: AiException) {
        e.error.name
    } catch (e: Exception) {
        e.javaClass.simpleName
    }
    val end = now()
    val decodeSeconds = (end - first).coerceAtLeast(1) / 1000.0
    return RunResult(
        engine = engine.name,
        task = task.name,
        ttftMs = if (gotFirst) first - start else null,
        totalMs = end - start,
        tokensPerSecond = if (gotFirst) ((chars - firstChars) / CHARS_PER_TOKEN) / decodeSeconds else null,
        outTokens = (chars / CHARS_PER_TOKEN).toInt(),
        error = error,
        thermal = thermal(),
    )
}

/** [prepareError] is set when the engine never got ready; it then has no runs. */
data class EngineReport(
    val engine: String,
    val where: Where,
    val prepareMs: Long,
    val runs: List<RunResult>,
    val prepareError: String? = null,
)

/**
 * The course's `runHarness`: for each engine, prepare once and record it as the cold start, one
 * warm-up run per task that is thrown away, then [runs] measured runs. The engine is closed before
 * the next one starts, also when it fails to prepare or the harness is stopped. Unlike the course,
 * a failed prepare doesn't end the whole harness: the engine gets a report with the error, and
 * [onReport] hands over each finished engine, so a Stop keeps what was measured.
 */
suspend fun runHarness(
    engines: List<InferenceEngine>,
    runs: Int = 5,
    tasks: List<Task> = TASKS,
    now: () -> Long,
    thermal: () -> Int,
    onProgress: (String) -> Unit = {},
    onReport: (EngineReport) -> Unit = {},
): List<EngineReport> = engines.map { engine ->
    val report = try {
        onProgress("${engine.name} · preparing")
        val prepareStart = now()
        val prepared = try {
            engine.prepare()
            null
        } catch (e: CancellationException) {
            throw e
        } catch (e: OutOfMemoryError) {
            "OutOfMemoryError"
        } catch (e: Exception) {
            (e as? AiException)?.error?.name ?: e.javaClass.simpleName
        }
        val prepareMs = now() - prepareStart
        if (prepared != null) {
            EngineReport(engine.name, engine.where, prepareMs, emptyList(), prepareError = prepared)
        } else {
            val results = mutableListOf<RunResult>()
            for (task in tasks) {
                onProgress("${engine.name} · ${task.name} · warm-up")
                measure(engine, task, now, thermal) // warm-up: thrown away
                repeat(runs) { i ->
                    onProgress("${engine.name} · ${task.name} · run ${i + 1} of $runs")
                    results += measure(engine, task, now, thermal)
                }
            }
            EngineReport(engine.name, engine.where, prepareMs, results)
        }
    } finally {
        engine.close()
    }
    onReport(report)
    report
}

/**
 * The course's percentile: the value at index `round((size - 1) × p)` of the sorted list. With 5
 * runs p90 is index 4, the worst run.
 */
fun <T : Comparable<T>> List<T>.pct(p: Double): T? =
    if (isEmpty()) null else sorted()[((size - 1) * p).roundToInt()]

/** The course's `Row`, renamed so it doesn't clash with Compose's `Row`. */
data class HarnessRow(
    val engine: String,
    val task: String,
    val ttftMedian: Long?,
    val ttftP90: Long?,
    val tpsMedian: Double?,
    val totalMedian: Long?,
    val errors: Int,
    val runs: Int,
)

/** Median for the typical case, p90 for the bad case, and the error count next to them. Failed runs only count as errors. */
fun EngineReport.rows(): List<HarnessRow> = runs.groupBy { it.task }.map { (task, rs) ->
    val ok = rs.filter { it.error == null }
    HarnessRow(
        engine, task,
        ttftMedian = ok.mapNotNull { it.ttftMs }.pct(0.5),
        ttftP90 = ok.mapNotNull { it.ttftMs }.pct(0.9),
        tpsMedian = ok.mapNotNull { it.tokensPerSecond }.pct(0.5),
        totalMedian = ok.map { it.totalMs }.pct(0.5),
        errors = rs.size - ok.size, runs = rs.size,
    )
}

/** The columns of the results table that have a best median. */
enum class HarnessColumn { FIRST_TOKEN, SPEED, TOTAL }

/**
 * For one task's [rows], the indices with the best median per column (ties all win): the soonest
 * first token, the highest speed, the shortest total. Nothing is best with fewer than two values.
 */
fun bestMedians(rows: List<HarnessRow>): Map<HarnessColumn, Set<Int>> {
    fun <T : Comparable<T>> best(value: (HarnessRow) -> T?, highest: Boolean): Set<Int> {
        val values = rows.withIndex().mapNotNull { (i, row) -> value(row)?.let { i to it } }
        if (values.size < 2) return emptySet()
        val target = if (highest) values.maxOf { it.second } else values.minOf { it.second }
        return values.filter { it.second == target }.map { it.first }.toSet()
    }
    return mapOf(
        HarnessColumn.FIRST_TOKEN to best({ it.ttftMedian }, highest = false),
        HarnessColumn.SPEED to best({ it.tpsMedian }, highest = true),
        HarnessColumn.TOTAL to best({ it.totalMedian }, highest = false),
    )
}

/**
 * Every run as CSV, to check the numbers in a spreadsheet and compare phones later. Speed is
 * written with a dot whatever the phone's language: a comma would split the cell in two.
 */
fun List<EngineReport>.toCsv(): String =
    "engine,task,ttft_ms,total_ms,tokens_per_s,out_tokens,error,thermal\n" +
        flatMap { it.runs }.joinToString("\n") {
            "${it.engine},${it.task},${it.ttftMs ?: ""},${it.totalMs}," +
                "${it.tokensPerSecond?.let { s -> String.format(Locale.US, "%.1f", s) } ?: ""}," +
                "${it.outTokens},${it.error ?: ""},${it.thermal}"
        }

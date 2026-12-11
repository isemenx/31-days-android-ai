package com.isem.thirtyonedaysofandroidai.domain

import java.io.File

/**
 * Day 11: two versions of a model side by side, the bytes against the quality. The course's probe
 * set and `bench`, with the phone's clock and memory reading injected so the domain stays pure.
 */

/** How a new conversation samples. [GREEDY] always takes the top token, so a question always gets the same reply. */
enum class Sampling { CHAT, GREEDY }

/** A question whose answer a program can check: the reply must contain every [mustContain], ignoring case. */
data class Probe(val question: String, val mustContain: List<String>)

val PROBES = listOf(
    Probe("What is the capital of Australia? One word.", listOf("canberra")),
    Probe("What is 17 times 23? Only the number.", listOf("391")),
    Probe("How many days are in a leap year? Only the number.", listOf("366")),
    Probe("Translate 'thank you' into French.", listOf("merci")),
    Probe("Is Kotlin statically typed? Answer yes or no.", listOf("yes")),
    Probe("Reply with only this JSON: {\"ok\": true}", listOf("\"ok\"", "true")),
    Probe("Which Android API runs deferrable background work that must survive a reboot? Two words or less.", listOf("workmanager")),
    Probe("Spell the word Android backwards, letters only.", listOf("diordna")),
    // Day 11's own two, for an app I'd build: a date format and a word in Ukrainian.
    Probe("Write the date 11 December 2026 in ISO format, only the date.", listOf("2026-12-11")),
    Probe("Translate 'thank you' into Ukrainian, one word.", listOf("дякую")),
)

const val SPEED_PROMPT = "Explain in about 120 words how an Android app should handle a slow network."

/** The speed prompt runs this many times; the middle speed counts. */
const val SPEED_RUNS = 3

fun Probe.passedBy(answer: String): Boolean = mustContain.all { answer.contains(it, ignoreCase = true) }

/** One probe's reply, kept so every failure can be read by a person: keyword checks are rough. */
data class ProbeAnswer(val probe: Probe, val answer: String, val passed: Boolean)

/** The course's `Bench`, plus the answers. [fileMb] and [ramMb] are in MB of 10^6 bytes and MiB, as the course measures them. */
data class Bench(
    val name: String,
    val fileMb: Long,
    val loadMs: Long,
    val ramMb: Int,
    val passed: Int,
    val total: Int,
    val tokensPerSecond: Double,
    val backend: String,
    val answers: List<ProbeAnswer> = emptyList(),
)

/** Where a bench is: shown as "Benching model-a… probe 3 of 8". */
sealed interface BenchStep {
    data object Loading : BenchStep
    data class Probing(val number: Int, val of: Int) : BenchStep
    data class Speed(val run: Int, val of: Int) : BenchStep
}

/** A model file: its name without `.litertlm`, and its size. */
data class ModelFile(val file: File, val sizeBytes: Long) {
    val name: String get() = file.name.removeSuffix(".litertlm")
    val sizeMb: Long get() = sizeBytes / 1_000_000
}

/**
 * The course's `bench`: load, measure the memory the model added, every probe in a fresh greedy
 * chat, the speed prompt [SPEED_RUNS] times keeping the middle speed, then close. The model is
 * closed whatever happens, also when the load fails or is cancelled, so two never stay loaded.
 * [memoryMb] is the app's memory (PSS) in the app; [now] is `SystemClock.elapsedRealtime`.
 */
suspend fun OnDeviceLlm.bench(
    model: ModelFile,
    probes: List<Probe> = PROBES,
    memoryMb: () -> Int,
    now: () -> Long,
    onStep: (BenchStep) -> Unit = {},
): Bench {
    try {
        onStep(BenchStep.Loading)
        val before = memoryMb()
        val loadMs = load(model.file)
        val ramMb = memoryMb() - before
        val answers = probes.mapIndexed { index, probe ->
            onStep(BenchStep.Probing(index + 1, probes.size))
            newChat(Sampling.GREEDY)
            val answer = StringBuilder()
            sendMeasured(probe.question, now) { answer.append(it) }
            ProbeAnswer(probe, answer.toString().trim(), probe.passedBy(answer.toString()))
        }
        val speeds = List(SPEED_RUNS) { run ->
            onStep(BenchStep.Speed(run + 1, SPEED_RUNS))
            newChat(Sampling.GREEDY)
            sendMeasured(SPEED_PROMPT, now) {}.tokensPerSecond
        }.sorted()
        return Bench(
            name = model.name,
            fileMb = model.sizeMb,
            loadMs = loadMs,
            ramMb = ramMb,
            passed = answers.count { it.passed },
            total = probes.size,
            tokensPerSecond = speeds[SPEED_RUNS / 2],
            backend = backend,
            answers = answers,
        )
    } finally {
        close()
    }
}

/** "Smaller model passes N of M probes at X% of the size": the smallest model against the largest. */
data class SizeTradeOff(val smaller: String, val passed: Int, val total: Int, val sizePercent: Int)

fun tradeOff(benches: List<Bench>): SizeTradeOff? {
    val smallest = benches.minByOrNull { it.fileMb } ?: return null
    val largest = benches.maxBy { it.fileMb }
    if (smallest === largest || largest.fileMb == 0L) return null
    val percent = Math.round(smallest.fileMb * 100.0 / largest.fileMb).toInt()
    return SizeTradeOff(smallest.name, smallest.passed, smallest.total, percent)
}

/** The table's rows that have a best value. Backend has none. */
enum class BenchRow { FILE, LOAD, MEMORY, PROBES, SPEED }

/**
 * For each row, the indices of [benches] with its best value (ties all win): the smallest file,
 * the fastest load, the least memory, the most probes and the highest speed. Nothing is best
 * when there is only one model to compare.
 */
fun bestOf(benches: List<Bench?>): Map<BenchRow, Set<Int>> {
    val done = benches.withIndex().filter { it.value != null }.map { IndexedValue(it.index, it.value!!) }
    if (done.size < 2) return emptyMap()
    fun <T : Comparable<T>> best(value: (Bench) -> T, highest: Boolean): Set<Int> {
        val target = if (highest) done.maxOf { value(it.value) } else done.minOf { value(it.value) }
        return done.filter { value(it.value) == target }.map { it.index }.toSet()
    }
    return mapOf(
        BenchRow.FILE to best({ it.fileMb }, highest = false),
        BenchRow.LOAD to best({ it.loadMs }, highest = false),
        BenchRow.MEMORY to best({ it.ramMb }, highest = false),
        BenchRow.PROBES to best({ it.passed.toDouble() / it.total }, highest = true),
        BenchRow.SPEED to best({ it.tokensPerSecond }, highest = true),
    )
}

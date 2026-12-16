package com.isem.thirtyonedaysofandroidai.domain

import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.math.sqrt

// Day 16 "Meaning as numbers", from the course: a sentence becomes a vector on the phone, and two
// vectors pointing the same way mean nearly the same thing.

// --- Cosine similarity, written by hand ---

fun dot(a: FloatArray, b: FloatArray): Float {
    require(a.size == b.size) { "Vectors from different models: ${a.size} and ${b.size}" }
    var sum = 0f
    for (i in a.indices) sum += a[i] * b[i]
    return sum
}

/** Scale a vector to length 1. Then cosine similarity is just the dot product. */
fun normalize(v: FloatArray): FloatArray {
    val length = sqrt(dot(v, v))
    return if (length == 0f) v else FloatArray(v.size) { v[it] / length }
}

fun cosine(a: FloatArray, b: FloatArray) = dot(normalize(a), normalize(b))

// --- The embedder ---

/**
 * EmbeddingGemma 2 (text, 270M), the plain CPU file from huggingface.co/litert-community/
 * embeddinggemma-2-text-270m-litert-lm (164,626,432 bytes). Pushed next to Gemma with adb; the bench
 * and the harness skip it, because it can't chat.
 */
const val EMBEDDING_FILE_NAME = "embeddinggemma-2-text-270m.litertlm"

/**
 * The course's Embedder: every vector comes back with length 1, so [dot] is the cosine. Each function
 * adds the prefix that tells the model what the text is for, so the rest of the app can't forget it.
 */
interface TextEmbedder {
    /** Vectors from different models can't be compared, so store this with each vector. */
    val modelId: String

    /** The model file is on the phone. */
    val isAvailable: Boolean

    /** The model is in memory, so the next call is fast. */
    val isLoaded: Boolean

    suspend fun forSimilarity(text: String): FloatArray
    suspend fun forQuery(text: String): FloatArray
    suspend fun forDocument(title: String, text: String): FloatArray

    /**
     * Lets the model go; the next call loads it again. Inside [using] the model stays until the
     * block ends, so the background never cuts a batch of sentences in half.
     */
    suspend fun close()

    /** Runs a batch of calls (the notes, the test pairs) that [close] waits for. */
    suspend fun <T> using(block: suspend () -> T): T = block()
}

/**
 * Lets a resource go only when nobody is using it: [release] during [using] waits for the last user,
 * so a closed model is never loaded again in the middle of a batch.
 */
class ReleaseGate(private val action: suspend () -> Unit) {
    private val mutex = Mutex()
    private var users = 0
    private var pending = false

    suspend fun <T> using(block: suspend () -> T): T {
        mutex.withLock { users++ }
        try {
            return block()
        } finally {
            withContext(NonCancellable) {
                mutex.withLock {
                    users--
                    if (users == 0 && pending) {
                        pending = false
                        action()
                    }
                }
            }
        }
    }

    /**
     * Releases now, or after the last [using] block ends. The release runs under the lock, so a batch
     * that starts meanwhile waits for it and then loads the model again from the start.
     */
    suspend fun release() {
        mutex.withLock {
            if (users > 0) pending = true else action()
        }
    }
}

// --- Similar notes ---

/**
 * The scores Day 16 hides: a note under the limit is "not similar". Measured on the Pixel 8 Pro with
 * the 13 test pairs: lowest SAME 0.85, highest diff 0.78, so the limit sits in the gap. Day 18 uses it
 * to decide when the AI should say "I don't know". The Meaning lab can change it ([LimitStore]); this
 * is the value until it does.
 */
const val DEFAULT_LIMIT = 0.82f

/** The limit as the Meaning lab sets it, kept between launches. [DEFAULT_LIMIT] until it is changed. */
interface LimitStore {
    val limit: Flow<Float>
    suspend fun set(limit: Float)
}

/** A limit on the slider's steps: 0.00 to 1.00 in hundredths. */
fun roundLimit(value: Float): Float = (kotlin.math.round(value.coerceIn(0f, 1f) * 100) / 100f)

/** The course's similarNotes: today every note is embedded each time, fine for 20 notes. */
suspend fun similarNotes(note: Note, all: List<Note>, embedder: TextEmbedder): List<Pair<Note, Float>> =
    embedder.using {
        fun Note.short() = "$title. $text".take(1000)
        val target = embedder.forSimilarity(note.short())
        all.filter { it.id != note.id }
            .map { it to dot(target, embedder.forSimilarity(it.short())) }
            .sortedByDescending { it.second }
            .take(3)
    }

// --- Finding your own limit ---

data class TestPair(val a: String, val b: String, val same: Boolean)

/** The course's pairs. Two mix Hindi typed in English letters with English: a hard test. */
val COURSE_PAIRS = listOf(
    TestPair("Dentist at 5 on Friday", "Doctor visit this week", true),
    TestPair("Electricity bill due on the 18th", "Pay for the power before Friday", true),
    TestPair("Buy milk and eggs", "Grocery list", true),
    TestPair("Mummy ki dawai laani hai", "Buy Mom's medicine", true),
    TestPair("Dentist at 5 on Friday", "Grocery list", false),
    TestPair("Electricity bill due on the 18th", "Riya's wedding is on Friday", false),
    TestPair("Buy milk and eggs", "Fix the login crash", false),
    TestPair("Mummy ki dawai laani hai", "Electricity bill due on the 18th", false),
)

/** Five pairs from my own life, in Ukrainian and across Ukrainian and English. */
val MY_PAIRS = listOf(
    TestPair("Записатися до стоматолога на пʼятницю", "Візит до лікаря цього тижня", true),
    TestPair("Оплатити комуналку до 20-го", "Pay the utility bills this month", true),
    TestPair("Купити хліб і молоко", "Список покупок", true),
    TestPair("Купити хліб і молоко", "Виправити краш на екрані входу", false),
    TestPair("Оплатити комуналку до 20-го", "День народження Олі в суботу", false),
)

val TEST_PAIRS = COURSE_PAIRS + MY_PAIRS

/** The course's scorePairs, without printing: each pair with its score. */
suspend fun scorePairs(embedder: TextEmbedder, pairs: List<TestPair> = TEST_PAIRS): List<Pair<TestPair, Float>> =
    pairs.map { p -> p to dot(embedder.forSimilarity(p.a), embedder.forSimilarity(p.b)) }

/** The lines the course prints: highest score first, then the lowest SAME and the highest diff. */
fun scoreLines(scores: List<Pair<TestPair, Float>>): List<String> {
    val lines = scores.sortedByDescending { it.second }.map { (p, s) ->
        "%.2f %s  %s | %s".format(java.util.Locale.US, s, if (p.same) "SAME" else "diff", p.a, p.b)
    }
    val gap = gapOf(scores.map { (p, s) -> p.same to s })
    return lines + listOf(
        "Lowest SAME: ${gap.lowestSame?.let { "%.2f".format(java.util.Locale.US, it) } ?: "-"}",
        "Highest diff: ${gap.highestDiff?.let { "%.2f".format(java.util.Locale.US, it) } ?: "-"}",
    )
}

/** A pair compared in the Meaning lab, with the "Same meaning" label the user set. */
data class ScoredPair(
    val id: Long = 0,
    val a: String,
    val b: String,
    val score: Float,
    val same: Boolean,
    val createdAt: Long = 0,
)

/** Good news is a clear gap: every SAME above every diff. The limit goes in the middle. */
data class Gap(val lowestSame: Float?, val highestDiff: Float?) {
    val isClear: Boolean get() = lowestSame != null && highestDiff != null && lowestSame > highestDiff
    /**
     * The middle of the two scores as the screen shows them (in hundredths), rounded half up, so
     * 0.85 and 0.78 give 0.82 even when the exact scores are 0.849 and 0.779.
     */
    val middle: Float?
        get() {
            if (lowestSame == null || highestDiff == null) return null
            val sum = hundredths(lowestSame) + hundredths(highestDiff)
            return ((sum + 1) / 2) / 100f
        }

    private fun hundredths(score: Float): Int = kotlin.math.round(score * 100).toInt()
}

/** [labelled] is (same, score). */
fun gapOf(labelled: List<Pair<Boolean, Float>>) = Gap(
    lowestSame = labelled.filter { it.first }.minOfOrNull { it.second },
    highestDiff = labelled.filterNot { it.first }.maxOfOrNull { it.second },
)

fun List<ScoredPair>.gap(): Gap = gapOf(map { it.same to it.score })

/** The Meaning lab history, kept between launches. */
interface PairStore {
    /** Highest score first. */
    fun all(): Flow<List<ScoredPair>>
    suspend fun add(pair: ScoredPair): Long
    suspend fun setSame(id: Long, same: Boolean)
    suspend fun setScore(id: Long, score: Float)
    suspend fun clear()
}

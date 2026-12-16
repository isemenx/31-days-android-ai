package com.isem.thirtyonedaysofandroidai.domain

import assertk.assertFailure
import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.hasMessage
import assertk.assertions.hasSize
import assertk.assertions.isCloseTo
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isInstanceOf
import assertk.assertions.isNull
import assertk.assertions.isSameInstanceAs
import assertk.assertions.isTrue
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test

class MeaningTest {

    @Test
    fun `dot adds the products of matching numbers`() {
        assertThat(dot(floatArrayOf(1f, 2f, 3f), floatArrayOf(4f, -5f, 6f))).isEqualTo(12f)
    }

    @Test
    fun `dot refuses vectors from different models`() {
        assertFailure { dot(floatArrayOf(1f, 2f), floatArrayOf(1f, 2f, 3f)) }
            .isInstanceOf<IllegalArgumentException>()
            .hasMessage("Vectors from different models: 2 and 3")
    }

    @Test
    fun `normalize scales a vector to length 1 and keeps its direction`() {
        val v = normalize(floatArrayOf(3f, 4f))
        assertThat(v[0]).isCloseTo(0.6f, 1e-6f)
        assertThat(v[1]).isCloseTo(0.8f, 1e-6f)
        assertThat(dot(v, v)).isCloseTo(1f, 1e-6f)
    }

    @Test
    fun `normalize leaves the zero vector as it is`() {
        val zero = floatArrayOf(0f, 0f)
        assertThat(normalize(zero)).isSameInstanceAs(zero)
    }

    @Test
    fun `cosine ignores length and reads the angle`() {
        assertThat(cosine(floatArrayOf(1f, 0f), floatArrayOf(5f, 0f))).isCloseTo(1f, 1e-6f)
        assertThat(cosine(floatArrayOf(1f, 0f), floatArrayOf(0f, 2f))).isCloseTo(0f, 1e-6f)
        assertThat(cosine(floatArrayOf(1f, 0f), floatArrayOf(-3f, 0f))).isCloseTo(-1f, 1e-6f)
        assertThat(cosine(floatArrayOf(1f, 1f), floatArrayOf(1f, 0f))).isCloseTo(0.7071f, 1e-4f)
    }

    @Test
    fun `similarNotes skips the note itself and keeps the three closest, highest first`() = runTest {
        val target = plainNote(1, "Dentist", "Friday at 5")
        val others = listOf(
            plainNote(2, "Doctor", "this week"),
            plainNote(3, "Groceries", "milk"),
            plainNote(4, "Clinic", "Monday"),
            plainNote(5, "Login crash", "fix"),
        )
        val embedder = FakeTextEmbedder(
            mapOf(
                "Dentist. Friday at 5" to floatArrayOf(1f, 0f),
                "Doctor. this week" to floatArrayOf(1f, 0.2f),
                "Groceries. milk" to floatArrayOf(0f, 1f),
                "Clinic. Monday" to floatArrayOf(1f, 0.6f),
                "Login crash. fix" to floatArrayOf(-1f, 0f),
            )
        )

        val similar = similarNotes(target, listOf(target) + others, embedder)

        assertThat(similar.map { it.first.id }).containsExactly(2L, 4L, 3L)
        assertThat(similar[0].second).isCloseTo(0.9806f, 1e-3f)
    }

    @Test
    fun `similarNotes sends at most 1000 characters of title and text`() = runTest {
        val long = "x".repeat(2000)
        val seen = mutableListOf<String>()
        val embedder = object : TextEmbedder by FakeTextEmbedder() {
            override suspend fun forSimilarity(text: String): FloatArray {
                seen += text
                return floatArrayOf(1f)
            }
        }

        similarNotes(plainNote(1, "T", long), listOf(plainNote(2, "U", long)), embedder)

        assertThat(seen.map { it.length }).containsExactly(1000, 1000)
    }

    @Test
    fun `similarNotes with no other notes is empty`() = runTest {
        val only = plainNote(1, "Only")
        assertThat(similarNotes(only, listOf(only), FakeTextEmbedder())).hasSize(0)
    }

    @Test
    fun `the gap is empty until both sides have a pair`() {
        assertThat(emptyList<ScoredPair>().gap()).isEqualTo(Gap(null, null))
        val onlySame = listOf(pair(0.8f, same = true), pair(0.6f, same = true)).gap()
        assertThat(onlySame.lowestSame).isEqualTo(0.6f)
        assertThat(onlySame.highestDiff).isNull()
        assertThat(onlySame.middle).isNull()
        assertThat(onlySame.isClear).isFalse()
        val onlyDiff = listOf(pair(0.3f, same = false), pair(0.4f, same = false)).gap()
        assertThat(onlyDiff.highestDiff).isEqualTo(0.4f)
        assertThat(onlyDiff.lowestSame).isNull()
    }

    @Test
    fun `a clear gap puts every SAME above every diff, the limit in the middle`() {
        val gap = listOf(pair(0.8f, true), pair(0.6f, true), pair(0.4f, false), pair(0.2f, false)).gap()
        assertThat(gap.lowestSame).isEqualTo(0.6f)
        assertThat(gap.highestDiff).isEqualTo(0.4f)
        assertThat(gap.isClear).isTrue()
        assertThat(gap.middle!!).isCloseTo(0.5f, 1e-6f)
    }

    @Test
    fun `the middle uses the scores as shown, so 0_849 and 0_779 give 0_82`() {
        val gap = listOf(pair(0.849f, true), pair(0.779f, false)).gap()
        assertThat(gap.middle).isEqualTo(0.82f)
    }

    @Test
    fun `a middle that falls on a half hundredth rounds up`() {
        assertThat(Gap(0.85f, 0.78f).middle).isEqualTo(0.82f)
        assertThat(Gap(0.86f, 0.78f).middle).isEqualTo(0.82f)
        assertThat(Gap(0.01f, 0f).middle).isEqualTo(0.01f)
    }

    @Test
    fun `overlapping scores are not a clear gap`() {
        val gap = listOf(pair(0.5f, true), pair(0.7f, false)).gap()
        assertThat(gap.isClear).isFalse()
        assertThat(gap.middle!!).isCloseTo(0.6f, 1e-6f)
    }

    @Test
    fun `the test pairs are the course's eight and five of mine with some Ukrainian`() {
        assertThat(COURSE_PAIRS).hasSize(8)
        assertThat(MY_PAIRS).hasSize(5)
        assertThat(TEST_PAIRS).hasSize(13)
        assertThat(MY_PAIRS.any { p -> (p.a + p.b).any { it in 'а'..'я' || it == 'і' || it == 'ї' } }).isTrue()
        assertThat(MY_PAIRS.any { it.same } && MY_PAIRS.any { !it.same }).isTrue()
    }

    @Test
    fun `scorePairs scores every pair and scoreLines prints them highest first with the gap`() = runTest {
        val pairs = listOf(TestPair("a", "b", true), TestPair("a", "c", false))
        val embedder = FakeTextEmbedder(
            mapOf("a" to floatArrayOf(1f, 0f), "b" to floatArrayOf(1f, 1f), "c" to floatArrayOf(0f, 1f))
        )

        val scores = scorePairs(embedder, pairs)
        val lines = scoreLines(scores)

        assertThat(scores.map { it.second }).containsExactly(dot(normalize(floatArrayOf(1f, 1f)), floatArrayOf(1f, 0f)), 0f)
        assertThat(lines).containsExactly(
            "0.71 SAME  a | b",
            "0.00 diff  a | c",
            "Lowest SAME: 0.71",
            "Highest diff: 0.00",
        )
    }

    @Test
    fun `release with nobody using it happens at once`() = runTest {
        var released = 0
        ReleaseGate { released++ }.release()
        assertThat(released).isEqualTo(1)
    }

    @Test
    fun `release during a batch waits for the batch to end`() = runTest {
        var released = 0
        val gate = ReleaseGate { released++ }
        val events = mutableListOf<String>()

        gate.using {
            events += "first"
            gate.release()
            events += "second, model still here: ${released == 0}"
        }

        assertThat(events).containsExactly("first", "second, model still here: true")
        assertThat(released).isEqualTo(1)
    }

    @Test
    fun `a batch that fails still lets the waiting release run`() = runTest {
        var released = 0
        val gate = ReleaseGate { released++ }

        assertFailure {
            gate.using {
                gate.release()
                error("boom")
            }
        }

        assertThat(released).isEqualTo(1)
    }

    @Test
    fun `a batch without a release in it releases nothing`() = runTest {
        var released = 0
        val gate = ReleaseGate { released++ }
        assertThat(gate.using { 42 }).isEqualTo(42)
        assertThat(released).isEqualTo(0)
    }

    @Test
    fun `nested batches release only after the outer one ends`() = runTest {
        var released = 0
        val gate = ReleaseGate { released++ }
        gate.using {
            gate.using { gate.release() }
            assertThat(released).isEqualTo(0)
        }
        assertThat(released).isEqualTo(1)
    }

    @Test
    fun `a limit sits on the slider's hundredths between 0 and 1`() {
        assertThat(roundLimit(0.815f)).isEqualTo(0.82f)
        assertThat(roundLimit(0.8149f)).isEqualTo(0.81f)
        assertThat(roundLimit(-0.3f)).isEqualTo(0f)
        assertThat(roundLimit(1.7f)).isEqualTo(1f)
    }

    private fun pair(score: Float, same: Boolean) = ScoredPair(a = "a", b = "b", score = score, same = same)
}

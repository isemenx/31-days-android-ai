package com.isem.thirtyonedaysofandroidai.domain

import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isCloseTo
import assertk.assertions.isEqualTo
import assertk.assertions.isGreaterThan
import assertk.assertions.isLessThan
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import kotlin.random.Random

class SamplerTest {

    @ParameterizedTest
    @ValueSource(doubles = [0.1, 0.5, 1.0, 1.5, 2.0])
    fun `probabilities add up to 1`(temperature: Double) {
        val total = probabilities(scores, temperature).sumOf { it.second }

        assertThat(total).isCloseTo(1.0, 1e-9)
    }

    @Test
    fun `probabilities are sorted from most to least likely`() {
        val words = probabilities(scores, 1.0).map { it.first }

        assertThat(words).containsExactly("flexible", "open", "fun", "everywhere", "chaotic", "purple")
    }

    @Test
    fun `temperature 1 is plain softmax`() {
        val flexible = probabilities(mapOf("a" to 1.0, "b" to 0.0), 1.0).first().second

        assertThat(flexible).isCloseTo(Math.E / (Math.E + 1), 1e-9)
    }

    @Test
    fun `low temperature makes the top word dominate`() {
        val top = probabilities(scores, 0.1).first()

        assertThat(top.first).isEqualTo("flexible")
        assertThat(top.second).isGreaterThan(0.98)
    }

    @Test
    fun `high temperature flattens the chances`() {
        val cold = probabilities(scores, 0.5).first().second
        val hot = probabilities(scores, 2.0).first().second

        assertThat(hot).isLessThan(cold)
        assertThat(probabilities(scores, 2.0).last().second).isGreaterThan(0.03)
    }

    @Test
    fun `top-K 1 keeps only flexible at full chance`() {
        val kept = shortlist(probabilities(scores, 2.0), topK = 1, topP = 1.0)

        assertThat(kept).containsExactly("flexible" to 1.0)
    }

    @Test
    fun `top-K keeps the best K words`() {
        val kept = shortlist(probabilities(scores, 1.0), topK = 3, topP = 1.0).map { it.first }

        assertThat(kept).containsExactly("flexible", "open", "fun")
    }

    @Test
    fun `top-P stops once the total reaches P`() {
        val words = listOf("a" to 0.5, "b" to 0.3, "c" to 0.15, "d" to 0.05)

        val kept = shortlist(words, topK = 4, topP = 0.75).map { it.first }

        // 0.5 < 0.75 so "b" stays; 0.8 >= 0.75 so "c" is cut.
        assertThat(kept).containsExactly("a", "b")
    }

    @Test
    fun `top-P always keeps the most likely word`() {
        val words = listOf("a" to 0.9, "b" to 0.1)

        assertThat(shortlist(words, topK = 2, topP = 0.1)).containsExactly("a" to 1.0)
    }

    @Test
    fun `shortlist rescales what is left to add up to 1`() {
        val kept = shortlist(listOf("a" to 0.4, "b" to 0.2, "c" to 0.4), topK = 2, topP = 1.0)

        assertThat(kept[0].second).isCloseTo(2.0 / 3, 1e-9)
        assertThat(kept[1].second).isCloseTo(1.0 / 3, 1e-9)
    }

    @Test
    fun `top-K 1 always picks flexible`() {
        val words = shortlist(probabilities(scores, 2.0), topK = 1, topP = 1.0)
        val random = Random(seed = 42)

        val picks = List(1_000) { pick(words, random) }.toSet()

        assertThat(picks).isEqualTo(setOf("flexible"))
    }

    @Test
    fun `pick walks down the list by the drawn number`() {
        val words = listOf("a" to 0.5, "b" to 0.3, "c" to 0.2)

        assertThat(pick(words, FixedRandom(0.0))).isEqualTo("a")
        assertThat(pick(words, FixedRandom(0.49))).isEqualTo("a")
        assertThat(pick(words, FixedRandom(0.5))).isEqualTo("b")
        assertThat(pick(words, FixedRandom(0.79))).isEqualTo("b")
        assertThat(pick(words, FixedRandom(0.81))).isEqualTo("c")
    }

    @Test
    fun `pick falls back to the last word when rounding leaves a remainder`() {
        val words = listOf("a" to 0.5, "b" to 0.49)

        assertThat(pick(words, FixedRandom(0.995))).isEqualTo("b")
    }

    /** A [Random] whose nextDouble() always returns [value]. */
    private class FixedRandom(private val value: Double) : Random() {
        override fun nextBits(bitCount: Int): Int = error("not used")
        override fun nextDouble(): Double = value
    }
}

package com.isem.thirtyonedaysofandroidai.domain

import assertk.assertThat
import assertk.assertions.containsAll
import assertk.assertions.hasSize
import assertk.assertions.isEqualTo
import assertk.assertions.isLessThanOrEqualTo
import assertk.assertions.isNotEqualTo
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.EnumSource
import kotlin.random.Random

class RoutingExamplesTest {

    @ParameterizedTest
    @EnumSource(Kind::class)
    fun `every task has three different examples, the first being Day 13's prompt`(kind: Kind) {
        val examples = EXAMPLES.getValue(kind)
        assertThat(examples.toSet()).hasSize(3)
        assertThat(examples.first()).isEqualTo(TASKS[kind.ordinal].prompt)
    }

    @ParameterizedTest
    @EnumSource(Kind::class)
    fun `every example fits on the phone`(kind: Kind) {
        EXAMPLES.getValue(kind).forEach {
            assertThat(estimateTokens(it)).isLessThanOrEqualTo(RoutingRules().deviceMaxInputTokens)
        }
    }

    @ParameterizedTest
    @EnumSource(Kind::class)
    fun `the next example is never the one already in the field`(kind: Kind) {
        val random = Random(14)
        EXAMPLES.getValue(kind).forEach { current ->
            repeat(20) { assertThat(nextExample(kind, current, random)).isNotEqualTo(current) }
        }
    }

    @Test
    fun `from typed text or an empty field any of the three can come up`() {
        val random = Random(14)
        val picked = (1..60).map { nextExample(Kind.SUMMARY, if (it % 2 == 0) "" else "my own text", random) }
        assertThat(picked.toSet()).hasSize(3)
        assertThat(EXAMPLES.getValue(Kind.SUMMARY)).containsAll(*picked.toSet().toTypedArray())
    }
}

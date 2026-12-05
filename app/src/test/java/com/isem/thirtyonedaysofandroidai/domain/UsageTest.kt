package com.isem.thirtyonedaysofandroidai.domain

import assertk.assertThat
import assertk.assertions.isCloseTo
import assertk.assertions.isEqualTo
import org.junit.jupiter.api.Test

class UsageTest {

    @Test
    fun `prices input at 0_30 and output at 2_50 dollars per million tokens`() {
        assertThat(Usage(input = 1_000_000, output = 0).usd).isCloseTo(0.30, 1e-12)
        assertThat(Usage(input = 0, output = 1_000_000).usd).isCloseTo(2.50, 1e-12)
        assertThat(Usage(input = 1_000, output = 200).usd).isCloseTo(0.0008, 1e-12)
    }

    @Test
    fun `tokens add input and output`() {
        assertThat(Usage(input = 120, output = 30).tokens).isEqualTo(150)
    }

    @Test
    fun `the app numbers the answers`() {
        assertThat(answerMessage(2, "I'd use remember.")).isEqualTo("Answer 2 of 5: I'd use remember.")
    }
}

package com.isem.thirtyonedaysofandroidai.domain

import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isNull
import org.junit.jupiter.api.Test

class ScorecardParserTest {

    @Test
    fun `reads the four lines of the course format`() {
        val reply = """
            Score: 7/10
            Strongest: Answer 2, clear split between rememberSaveable and the ViewModel.
            Weakest: Answer 4, derivedStateOf without saying when it helps.
            Study next: Recomposition and stability
        """.trimIndent()

        assertThat(parseScorecard(reply)).isEqualTo(
            Scorecard(
                score = 7,
                strongest = "Answer 2, clear split between rememberSaveable and the ViewModel.",
                weakest = "Answer 4, derivedStateOf without saying when it helps.",
                studyNext = "Recomposition and stability",
            ),
        )
    }

    @Test
    fun `accepts markdown labels, any case and text before the block`() {
        val reply = """
            Thanks, that's the end of the interview.

            **Score:** 4 / 10
            **strongest:** Answer 1
            **Weakest:** Answer 3
            **STUDY NEXT:** Flows
        """.trimIndent()

        assertThat(parseScorecard(reply)).isEqualTo(Scorecard(4, "Answer 1", "Answer 3", "Flows"))
    }

    @Test
    fun `a value can continue on the next line`() {
        val reply = "Score: 8/10\nStrongest: Answer 5,\nbecause it named the trade-off.\nWeakest: Answer 1\nStudy next: Testing"

        assertThat(parseScorecard(reply)?.strongest).isEqualTo("Answer 5, because it named the trade-off.")
    }

    @Test
    fun `the first of a repeated label wins`() {
        val reply = "Score: 6/10\nScore: 9/10\nStrongest: A\nWeakest: B\nStudy next: C"

        assertThat(parseScorecard(reply)?.score).isEqualTo(6)
    }

    @Test
    fun `a missing line means no scorecard`() {
        assertThat(parseScorecard("Score: 7/10\nStrongest: A\nWeakest: B")).isNull()
        assertThat(parseScorecard("Strongest: A\nWeakest: B\nStudy next: C")).isNull()
    }

    @Test
    fun `an empty value means no scorecard`() {
        assertThat(parseScorecard("Score: 7/10\nStrongest:\nWeakest: B\nStudy next: C")).isNull()
    }

    @Test
    fun `a score outside 0 to 10 or without a number means no scorecard`() {
        assertThat(parseScorecard("Score: 11/10\nStrongest: A\nWeakest: B\nStudy next: C")).isNull()
        assertThat(parseScorecard("Score: great\nStrongest: A\nWeakest: B\nStudy next: C")).isNull()
    }

    @Test
    fun `another question is not a scorecard`() {
        assertThat(parseScorecard("How would you test a ViewModel that uses a Flow?")).isNull()
    }

    @Test
    fun `indented lines are not labels`() {
        val reply = "  Score: 7/10\n  Strongest: A\n  Weakest: B\n  Study next: C"

        assertThat(parseScorecard(reply)).isNull()
    }
}

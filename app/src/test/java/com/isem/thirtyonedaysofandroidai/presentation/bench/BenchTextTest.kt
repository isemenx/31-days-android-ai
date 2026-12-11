package com.isem.thirtyonedaysofandroidai.presentation.bench

import assertk.assertThat
import assertk.assertions.isEqualTo
import org.junit.jupiter.api.Test

class BenchTextTest {

    private val lines = listOf(
        TableLine("File", listOf("584 MB", "2,588 MB"), best = setOf(0)),
        TableLine("Backend", listOf("GPU", "Out of memory")),
        TableLine("Speed", listOf("33.5", "—"), best = setOf(0)),
    )

    @Test
    fun `columns line up, the best values get a star and the trade-off line comes last`() {
        val text = plainTable("Model bench", listOf("gemma3-1b-it-int4", "gemma-4-E2B-it"), lines, "Smaller model passes 5 of 10 probes at 23% of the size.")

        assertThat(text).isEqualTo(
            """
            Model bench
                     gemma3-1b-it-int4  gemma-4-E2B-it
            File     584 MB*            2,588 MB
            Backend  GPU                Out of memory
            Speed    33.5*              —
            Smaller model passes 5 of 10 probes at 23% of the size.
            """.trimIndent(),
        )
    }

    @Test
    fun `no trade-off line and no trailing spaces when there is one model`() {
        val text = plainTable("Model bench", listOf("only"), listOf(TableLine("File", listOf("584 MB"))), null)

        assertThat(text).isEqualTo("Model bench\n      only\nFile  584 MB")
    }
}

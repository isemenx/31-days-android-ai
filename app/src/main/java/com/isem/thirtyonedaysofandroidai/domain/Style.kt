package com.isem.thirtyonedaysofandroidai.domain

/** How the reviewer is steered: no system instruction, a persona, or a persona plus examples. */
enum class Style { PLAIN, PERSONA, EXAMPLES }

/** Creates the [GeminiClient] for a [Style]; each style has its own system instruction. */
fun interface GeminiClientFactory {
    fun create(style: Style): GeminiClient
}

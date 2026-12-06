package com.isem.thirtyonedaysofandroidai.data

import assertk.assertFailure
import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEqualTo
import com.isem.thirtyonedaysofandroidai.domain.Question
import org.junit.jupiter.api.Test

// Runs on the real org.json (testImplementation), since Android's copy is only stubs on the JVM.
class ParseQuizTest {

    @Test
    fun `reads every question in the schema shape`() {
        val json = """
            {"questions": [
              {"question": "Capital of Norway?", "options": ["Oslo", "Bergen", "Rome", "Paris"],
               "answer": 0, "explanation": "Oslo is the capital.", "level": "easy"},
              {"question": "Largest planet?", "options": ["Mars", "Jupiter", "Venus", "Earth"],
               "answer": 1, "explanation": "Jupiter is the largest.", "level": "medium"}
            ]}
        """.trimIndent()

        assertThat(parseQuiz(json)).containsExactly(
            Question("Capital of Norway?", listOf("Oslo", "Bergen", "Rome", "Paris"), 0, "Oslo is the capital.", "easy"),
            Question("Largest planet?", listOf("Mars", "Jupiter", "Venus", "Earth"), 1, "Jupiter is the largest.", "medium"),
        )
    }

    @Test
    fun `keeps a question with the wrong number of options, for isValid to drop`() {
        val json = """{"questions": [{"question": "Q?", "options": ["A", "B"], "answer": 0, "explanation": "E", "level": "hard"}]}"""
        assertThat(parseQuiz(json).single().options.size).isEqualTo(2)
    }

    @Test
    fun `an empty list of questions gives an empty list`() {
        assertThat(parseQuiz("""{"questions": []}""")).isEqualTo(emptyList())
    }

    @Test
    fun `broken JSON throws`() {
        assertFailure { parseQuiz("""{"questions": [{"question": "Q?", """) }
    }

    @Test
    fun `a missing field throws`() {
        assertFailure { parseQuiz("""{"questions": [{"question": "Q?", "options": [], "answer": 0, "level": "easy"}]}""") }
    }

    @Test
    fun `text around the JSON throws`() {
        assertFailure { parseQuiz("Here is your quiz: ```json {}```") }
    }
}

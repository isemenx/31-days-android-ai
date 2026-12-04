package com.isem.thirtyonedaysofandroidai.domain

import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isNull
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource

class RoastParserTest {

    @Test
    fun `reads a reply in the format of the examples`() {
        val reply = """
            Roast: Three !! in one line. That's not null safety, that's a trust exercise.
            Fix: val name = user?.profile?.name ?: "Guest"
            Score: 2/10
        """.trimIndent()

        assertThat(parseRoast(reply)).isEqualTo(
            RoastResult(
                roast = "Three !! in one line. That's not null safety, that's a trust exercise.",
                fix = "val name = user?.profile?.name ?: \"Guest\"",
                score = 2,
            ),
        )
    }

    @Test
    fun `a fix can span several lines inside a code fence`() {
        val reply = """
            Roast: Sleeping on the main thread. The ANR dialog says hi.
            Fix:
            ```kotlin
            suspend fun loadUsers() {
                val users = api.getUsers()
                textView.text = users.toString()
            }
            ```
            Score: 1/10
        """.trimIndent()

        assertThat(parseRoast(reply)?.fix).isEqualTo(
            """
            suspend fun loadUsers() {
                val users = api.getUsers()
                textView.text = users.toString()
            }
            """.trimIndent(),
        )
    }

    @Test
    fun `a fence that opens on the fix line still lets the score be read`() {
        val reply = """
            Roast: Immortal coroutine.
            Fix: ```kotlin
            viewModelScope.launch { loadUsers() }
            ```
            Score: 3/10
        """.trimIndent()

        assertThat(parseRoast(reply)).isEqualTo(
            RoastResult("Immortal coroutine.", "viewModelScope.launch { loadUsers() }", 3),
        )
    }

    @Test
    fun `an indented line that looks like a label stays part of the fix`() {
        val reply = """
            Roast: A data class with one field. Minimalism.
            Fix: data class Snippet(
                code: String,
                score: Int,
            )
            Score: 6/10
        """.trimIndent()

        assertThat(parseRoast(reply)?.fix).isEqualTo(
            """
            data class Snippet(
                code: String,
                score: Int,
            )
            """.trimIndent(),
        )
    }

    @Test
    fun `a label inside a code fence is code, not a label`() {
        val reply = """
            Roast: Fine.
            Fix:
            ```
            Score: Int = 0
            ```
            Score: 7/10
        """.trimIndent()

        val result = parseRoast(reply)

        assertThat(result?.fix).isEqualTo("Score: Int = 0")
        assertThat(result?.score).isEqualTo(7)
    }

    @Test
    fun `markdown bold labels and lower case are accepted`() {
        val reply = """
            **Roast:** GlobalScope. Bold of you to assume the user stays.
            **fix:** viewModelScope.launch { loadUsers() }
            **Score:** 3/10
        """.trimIndent()

        assertThat(parseRoast(reply)).isEqualTo(
            RoastResult(
                roast = "GlobalScope. Bold of you to assume the user stays.",
                fix = "viewModelScope.launch { loadUsers() }",
                score = 3,
            ),
        )
    }

    @Test
    fun `an echoed code line before the roast is ignored`() {
        val reply = """
            Code: GlobalScope.launch { loadUsers() }
            Roast: Immortal coroutine.
            Fix: viewModelScope.launch { loadUsers() }
            Score: 3/10
        """.trimIndent()

        assertThat(parseRoast(reply)?.roast).isEqualTo("Immortal coroutine.")
    }

    @Test
    fun `a score without out of ten is read as a plain number`() {
        val reply = "Roast: Fine.\nFix: val x = 1\nScore: 8"

        assertThat(parseRoast(reply)?.score).isEqualTo(8)
    }

    @Test
    fun `the first roast wins when the model repeats a label`() {
        val reply = "Roast: First.\nFix: val x = 1\nScore: 4/10\nRoast: Second."

        assertThat(parseRoast(reply)?.roast).isEqualTo("First.")
    }

    @ParameterizedTest
    @ValueSource(
        strings = [
            "Send me code, not poetry. I review pull requests, not feelings.",
            "Roast: No fix here.\nScore: 3/10",
            "Fix: val x = 1\nScore: 3/10",
            "Roast: No score.\nFix: val x = 1",
            "Roast: Too good.\nFix: val x = 1\nScore: 11/10",
            "Roast: What score?\nFix: val x = 1\nScore: great",
            "Roast:\nFix: val x = 1\nScore: 5/10",
            "Roast: Empty fix.\nFix:\nScore: 5/10",
            "",
        ],
    )
    fun `returns null when a label is missing or empty`(reply: String) {
        assertThat(parseRoast(reply)).isNull()
    }
}

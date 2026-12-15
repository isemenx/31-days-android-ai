package com.isem.thirtyonedaysofandroidai.data

import assertk.assertFailure
import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isNull
import com.isem.thirtyonedaysofandroidai.domain.RawNote
import org.junit.jupiter.api.Test

// Runs on the real org.json (testImplementation), since Android's copy is only stubs on the JVM.
class ParseNoteTest {

    @Test
    fun `reads every field of the schema`() {
        val json = """
            {"readable": true, "kind": "invite", "title": "Anna's party", "text": "Party!\nSat 19 Dec",
             "date": "2026-12-19", "amount": null, "todos": ["Reply by Thursday", "Buy a gift"], "unsure": ["19"]}
        """.trimIndent()

        assertThat(parseNote(json)).isEqualTo(
            RawNote(
                readable = true, kind = "invite", title = "Anna's party", text = "Party!\nSat 19 Dec",
                date = "2026-12-19", amount = null, todos = listOf("Reply by Thursday", "Buy a gift"), unsure = listOf("19"),
            )
        )
    }

    @Test
    fun `a JSON null date is null, not the text null`() {
        val note = parseNote("""{"readable": true, "kind": "other", "title": "T", "text": "x", "date": null, "amount": 12.5, "todos": [], "unsure": []}""")
        assertThat(note.date).isNull()
        assertThat(note.amount).isEqualTo(12.5)
    }

    @Test
    fun `missing nullable fields are null and missing lists are empty`() {
        val note = parseNote("""{"readable": false, "kind": "other", "title": "", "text": ""}""")
        assertThat(note.date).isNull()
        assertThat(note.amount).isNull()
        assertThat(note.todos).isEqualTo(emptyList())
        assertThat(note.unsure).isEqualTo(emptyList())
        assertThat(note.readable).isEqualTo(false)
    }

    @Test
    fun `an amount the model wrote as text is no amount`() {
        assertThat(parseNote("""{"readable": true, "kind": "bill", "title": "T", "text": "x", "amount": "about 40"}""").amount).isNull()
    }

    @Test
    fun `broken JSON throws`() {
        assertFailure { parseNote("""{"readable": true, "kind": """) }
    }
}

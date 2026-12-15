package com.isem.thirtyonedaysofandroidai.domain

import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEqualTo
import assertk.assertions.isInstanceOf
import assertk.assertions.isNull
import assertk.assertions.prop
import org.junit.jupiter.api.Test

class YaadTest {

    private fun raw(
        readable: Boolean = true,
        kind: String = "bill",
        title: String = "Electricity bill",
        text: String = "Amount due 84.20",
        date: String? = "2026-12-28",
        amount: Double? = 84.2,
        todos: List<String> = listOf("Pay the bill"),
        unsure: List<String> = emptyList(),
    ) = RawNote(readable, kind, title, text, date, amount, todos, unsure)

    private fun read(r: RawNote, path: String? = "/photo.jpg") = r.check(path) as PhotoResult.Read

    @Test
    fun `a good reply becomes a note with the photo path`() {
        val result = read(raw(unsure = listOf("84.20")))
        assertThat(result.note).isEqualTo(
            Note(
                kind = NoteKind.BILL, title = "Electricity bill", text = "Amount due 84.20", date = "2026-12-28",
                amount = 84.2, todos = "Pay the bill", photoPath = "/photo.jpg",
            )
        )
        assertThat(result.unsure).containsExactly("84.20")
    }

    @Test
    fun `not readable is Unreadable`() {
        assertThat(raw(readable = false).check(null)).isEqualTo(PhotoResult.Unreadable)
    }

    @Test
    fun `readable but no text is Unreadable`() {
        assertThat(raw(text = "  \n ").check(null)).isEqualTo(PhotoResult.Unreadable)
    }

    @Test
    fun `a date that is not a real date is dropped`() {
        assertThat(read(raw(date = "2026-02-30")).note.date).isNull()
        assertThat(read(raw(date = "Friday")).note.date).isNull()
        assertThat(read(raw(date = "null")).note.date).isNull()
    }

    @Test
    fun `no date stays no date`() {
        assertThat(read(raw(date = null)).note.date).isNull()
    }

    @Test
    fun `a real date is kept, without spaces`() {
        assertThat(read(raw(date = " 2026-12-18 ")).note.date).isEqualTo("2026-12-18")
    }

    @Test
    fun `an amount of zero or less is dropped`() {
        assertThat(read(raw(amount = 0.0)).note.amount).isNull()
        assertThat(read(raw(amount = -5.0)).note.amount).isNull()
        assertThat(read(raw(amount = Double.POSITIVE_INFINITY)).note.amount).isNull()
    }

    @Test
    fun `a blank title becomes Untitled`() {
        assertThat(read(raw(title = "  ")).note.title).isEqualTo("Untitled")
    }

    @Test
    fun `to-dos are one per line without empty lines`() {
        assertThat(read(raw(todos = listOf("Pay", " ", " Call Anna "))).note.todos).isEqualTo("Pay\nCall Anna")
    }

    @Test
    fun `an unknown kind is other`() {
        assertThat(read(raw(kind = "receipt")).note.kind).isEqualTo(NoteKind.OTHER)
        assertThat(NoteKind.of(" Whiteboard ")).isEqualTo(NoteKind.WHITEBOARD)
    }

    @Test
    fun `blank unsure words are dropped`() {
        assertThat(read(raw(unsure = listOf("", "Anna", " "))).unsure).containsExactly("Anna")
    }

    @Test
    fun `cleanDate and cleanAmount on their own`() {
        assertThat(cleanDate("2028-02-29")).isEqualTo("2028-02-29")
        assertThat(cleanDate("2027-02-29")).isNull()
        assertThat(cleanAmount(0.01)).isEqualTo(0.01)
        assertThat(cleanAmount(null)).isNull()
        assertThat(raw().check(null)).isInstanceOf(PhotoResult.Read::class).prop(PhotoResult.Read::note).prop(Note::photoPath).isNull()
    }
}

package com.isem.thirtyonedaysofandroidai.presentation.yaad

import androidx.navigation3.runtime.NavKey
import assertk.assertThat
import assertk.assertions.containsExactly
import org.junit.jupiter.api.Test

class YaadNavigationTest {

    private fun stack(vararg keys: NavKey): MutableList<NavKey> = keys.toMutableList()

    @Test
    fun `a new note goes on top`() {
        val backStack = stack(NotesKey)
        backStack.openNote(1)
        assertThat(backStack).containsExactly(NotesKey, NoteKey(1))
    }

    @Test
    fun `a similar note that isn't open yet goes on top`() {
        val backStack = stack(NotesKey, NoteKey(1))
        backStack.openNote(2)
        assertThat(backStack).containsExactly(NotesKey, NoteKey(1), NoteKey(2))
    }

    @Test
    fun `going back to the first note drops what was opened after it`() {
        val backStack = stack(NotesKey, NoteKey(1), NoteKey(2))
        backStack.openNote(1)
        assertThat(backStack).containsExactly(NotesKey, NoteKey(1))
    }

    @Test
    fun `bouncing between two notes never grows the stack`() {
        val backStack = stack(NotesKey)
        repeat(5) { backStack.openNote(1); backStack.openNote(2) }
        assertThat(backStack).containsExactly(NotesKey, NoteKey(1), NoteKey(2))
    }

    @Test
    fun `opening the note on top keeps the stack as it is`() {
        val backStack = stack(NotesKey, NoteKey(1))
        backStack.openNote(1)
        assertThat(backStack).containsExactly(NotesKey, NoteKey(1))
    }

    @Test
    fun `screens opened from a note close with it`() {
        val backStack = stack(NotesKey, NoteKey(1), NoteKey(2), PhotoKey("p.jpg"))
        backStack.openNote(1)
        assertThat(backStack).containsExactly(NotesKey, NoteKey(1))
    }

    @Test
    fun `screens under the first note stay`() {
        val backStack = stack(NotesKey, SearchKey(), NoteKey(3), NoteKey(4))
        backStack.openNote(3)
        assertThat(backStack).containsExactly(NotesKey, SearchKey(), NoteKey(3))
    }

    @Test
    fun `a note opened from Ask carries the quote`() {
        val backStack = stack(NotesKey, AskKey)
        backStack.openNote(1, "fee 1,240")
        assertThat(backStack).containsExactly(NotesKey, AskKey, NoteKey(1, "fee 1,240"))
    }

    @Test
    fun `a new quote for an open note replaces the old one instead of stacking`() {
        val backStack = stack(NotesKey, AskKey, NoteKey(1, "old words"), NoteKey(2))
        backStack.openNote(1, "new words")
        assertThat(backStack).containsExactly(NotesKey, AskKey, NoteKey(1, "new words"))
    }

    @Test
    fun `a similar note without a quote keeps the highlight`() {
        val backStack = stack(NotesKey, AskKey, NoteKey(1, "fee"), NoteKey(2))
        backStack.openNote(1)
        assertThat(backStack).containsExactly(NotesKey, AskKey, NoteKey(1, "fee"))
    }
}

package com.isem.thirtyonedaysofandroidai.presentation.yaad

import com.isem.thirtyonedaysofandroidai.domain.AiError
import com.isem.thirtyonedaysofandroidai.domain.Note
import com.isem.thirtyonedaysofandroidai.domain.NoteKind
import com.isem.thirtyonedaysofandroidai.domain.SizeResult
import com.isem.thirtyonedaysofandroidai.domain.cleanAmount
import com.isem.thirtyonedaysofandroidai.domain.cleanDate

/** Where the photo came from, so Retake opens the same thing again. */
enum class PhotoSource { CAMERA, GALLERY }

/** The course's UiState: Idle, Reading, Review, Unreadable, Error with a reason. */
sealed interface YaadStep {
    data object Idle : YaadStep
    data object Reading : YaadStep
    data class Review(val draft: ReviewDraft, val unsure: List<String>) : YaadStep
    data object Unreadable : YaadStep
    data class Error(val error: AiError) : YaadStep
}

/**
 * The note as the person edits it on the Review page. [amount] is the text in the field, so a half-typed
 * "12," doesn't jump around; [sourceUri] is the photo as picked, for the size test.
 */
data class ReviewDraft(
    val kind: NoteKind,
    val title: String,
    val date: String?,
    val amount: String,
    val todos: String,
    val text: String,
    val photoPath: String?,
    val sourceUri: String?,
) {
    /** Blank is no amount; "12,50" and "12.50" are both 12.5; anything else is not a number. */
    val amountValue: Double? get() = amount.trim().replace(',', '.').toDoubleOrNull()
    val amountValid: Boolean get() = amount.isBlank() || (amountValue?.let { cleanAmount(it) } != null)

    /** Typed by hand, not read from a photo, so nothing goes to Gemini. */
    val typed: Boolean get() = photoPath == null && sourceUri == null

    /** A typed note needs a title or some text; a read photo always has text. */
    val canSave: Boolean get() = amountValid && (!typed || title.isNotBlank() || text.isNotBlank())

    fun toNote(): Note = Note(
        kind = kind,
        title = title.trim().ifBlank { "Untitled" },
        text = text.trim(),
        date = cleanDate(date),
        amount = cleanAmount(amountValue),
        todos = todos.lines().map { it.trim() }.filter { it.isNotEmpty() }.joinToString("\n"),
        photoPath = photoPath,
    )

    companion object {
        /** An empty draft for "Type a note". */
        fun typed() = ReviewDraft(NoteKind.OTHER, title = "", date = null, amount = "", todos = "", text = "", photoPath = null, sourceUri = null)

        fun of(note: Note, sourceUri: String?) = ReviewDraft(
            kind = note.kind,
            title = note.title,
            date = note.date,
            amount = note.amount?.let(::formatAmount).orEmpty(),
            todos = note.todos,
            text = note.text,
            photoPath = note.photoPath,
            sourceUri = sourceUri,
        )
    }
}

/** 42.0 shows as "42", 12.5 as "12.5": no trailing ".0" in the field. */
fun formatAmount(amount: Double): String =
    if (amount % 1.0 == 0.0) amount.toLong().toString() else amount.toString()

/** The size test on the Review page (course step 6). */
data class SizeTest(
    val running: Boolean = false,
    val rows: List<SizeResult> = emptyList(),
    val error: AiError? = null,
)

data class YaadUiState(
    val notes: List<Note> = emptyList(),
    val step: YaadStep = YaadStep.Idle,
    val retrying: AiError? = null,
    val lastSource: PhotoSource? = null,
    val sizes: SizeTest = SizeTest(),
)

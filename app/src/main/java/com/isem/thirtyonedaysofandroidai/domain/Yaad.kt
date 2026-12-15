package com.isem.thirtyonedaysofandroidai.domain

import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

// Day 15 "AI that sees", from the course: a photo becomes a note. Days 16–21 read the same notes.

/** What the photo was. The model picks one; anything else it says becomes [OTHER]. */
enum class NoteKind(val wire: String) {
    BILL("bill"), INVITE("invite"), WHITEBOARD("whiteboard"), HANDWRITTEN("handwritten"), OTHER("other");

    companion object {
        fun of(wire: String): NoteKind = entries.firstOrNull { it.wire == wire.trim().lowercase() } ?: OTHER
    }
}

/**
 * The course's Note. [date] is "YYYY-MM-DD" or null when the photo doesn't say; [todos] is one per line.
 * [photoPath] is the app's own copy of the photo, because the picker's link expires.
 */
data class Note(
    val id: Long = 0,
    val kind: NoteKind,
    val title: String,
    val text: String,
    val date: String?,
    val amount: Double?,
    val todos: String,
    val photoPath: String?,
    val createdAt: Long = 0,
)

/** What the model said, before any checks. Nullable fields are where the photo may not say. */
data class RawNote(
    val readable: Boolean,
    val kind: String,
    val title: String,
    val text: String,
    val date: String?,
    val amount: Double?,
    val todos: List<String>,
    val unsure: List<String>,
)

sealed interface PhotoResult {
    /** A note to review; [unsure] lists the words and numbers the model could not read clearly. */
    data class Read(val note: Note, val unsure: List<String>) : PhotoResult
    data object Unreadable : PhotoResult
}

/** Only a real calendar date survives: the model can't put a note on "2026-02-30" or on "null". */
fun cleanDate(date: String?): String? =
    date?.trim()?.takeIf { runCatching { LocalDate.parse(it) }.isSuccess }

/** An amount of zero or less is no amount. */
fun cleanAmount(amount: Double?): Double? = amount?.takeIf { it > 0 && it.isFinite() }

/** The course's checks on the reply: a blurry photo or one with no text is [PhotoResult.Unreadable]. */
fun RawNote.check(photoPath: String?, createdAt: Long = 0): PhotoResult {
    if (!readable || text.isBlank()) return PhotoResult.Unreadable
    val note = Note(
        kind = NoteKind.of(kind),
        title = title.trim().ifBlank { "Untitled" },
        text = text.trim(),
        date = cleanDate(date),
        amount = cleanAmount(amount),
        todos = todos.map { it.trim() }.filter { it.isNotEmpty() }.joinToString("\n"),
        photoPath = photoPath,
        createdAt = createdAt,
    )
    return PhotoResult.Read(note, unsure.map { it.trim() }.filter { it.isNotEmpty() })
}

/** The notes table. Newest first. */
interface NoteStore {
    fun all(): Flow<List<Note>>
    suspend fun insert(note: Note): Long
    suspend fun byId(id: Long): Note?
}

/** Turns a photo (a content:// or file uri as text) into a note. Today's date lets it resolve "this Friday". */
interface PhotoReader {
    suspend fun read(uri: String, today: LocalDate): PhotoResult

    /** Deletes the app's copy of a photo that was not saved as a note. */
    suspend fun delete(photoPath: String)

    /** Step 6: the same photo at several sizes, to find the smallest one that still reads. */
    suspend fun compareSizes(uri: String, today: LocalDate, sides: List<Int> = SIZE_SIDES): List<SizeResult>
}

val SIZE_SIDES = listOf(384, 1024, 2048)

/** One row of the size test: what was sent ([kb], [imageTokens]), how long it took and what came back. */
data class SizeResult(
    val maxSide: Int,
    val kb: Int,
    val imageTokens: Int?,
    val ms: Long,
    val result: PhotoResult?,
)

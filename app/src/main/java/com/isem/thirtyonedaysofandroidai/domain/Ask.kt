package com.isem.thirtyonedaysofandroidai.domain

import java.util.Locale

// Day 18 "RAG": answer a question from the user's own notes and prove every fact with a quote.
// The course's steps 1–4: gather the sources, write the prompt, check every quote, put it together.
// The model and its JSON live in data/Ask.kt; this file is pure Kotlin.

// --- 1. Gather the sources ---

/** A chunk the model may read, numbered from 1 so the model can cite it. */
data class Source(val number: Int, val note: Note, val text: String)

/**
 * The course's MIN_SCORE, measured for Ask on the Pixel 8 Pro. A question and a chunk (the search prefixes)
 * score lower than two notes (Day 16's similarity prefix, limit 0.82): the note that answered scored 0.72–0.83,
 * notes that only mentioned the topic 0.69–0.71, unrelated ones 0.53–0.65. With 0.82, 2 of 5 answerable
 * questions lost their note (0.74, 0.78); 0.68 keeps them and still drops the unrelated chunks.
 */
const val MIN_SCORE = 0.68f

/** How many words a chunk must share with the question to pass on words alone, so names and numbers still work. */
const val MIN_WORDS = 2

/**
 * A chunk passes when its meaning is at or above [limit] or it has [MIN_WORDS] of the question's words.
 * Small words like "what" and "the" are already left out by [queryWords].
 */
fun passes(hit: Hit, limit: Float): Boolean = hit.cosine >= limit || hit.words >= MIN_WORDS

/**
 * The course's gather(): yesterday's hybrid search, the weak chunks dropped, the rest numbered from 1.
 * [onHits] sees every hit before the filter, so a log can show what the limit dropped.
 */
suspend fun gather(
    question: String,
    index: NoteIndex,
    notes: NoteStore,
    limit: Float = MIN_SCORE,
    k: Int = 5,
    onHits: (List<Hit>) -> Unit = {},
): List<Source> =
    index.search(question, k)
        .also(onHits)
        .filter { passes(it, limit) }
        .mapNotNull { hit -> notes.byId(hit.noteId)?.let { it to hit.text } }
        .mapIndexed { i, (note, text) -> Source(i + 1, note, text) }

// --- 2. The prompt ---

/** Sources first, question last. */
fun buildPrompt(question: String, sources: List<Source>): String = buildString {
    appendLine("SOURCES")
    for (s in sources) {
        appendLine("[${s.number}] ${s.note.title} (${s.note.date ?: "no date"})")
        appendLine(s.text)
        appendLine()
    }
    appendLine("QUESTION")
    append(question)
}

/** The reply as the schema shapes it, before any check. */
data class RawAnswer(val found: Boolean, val answer: String, val citations: List<RawCitation>)

data class RawCitation(val source: Int, val quote: String)

/** The model that answers from the notes. Returns null when its reply isn't the JSON the schema asks for. */
fun interface NotesModel {
    suspend fun answer(prompt: String): RawAnswer?
}

// --- 3. Check every quote ---

data class Citation(val source: Source, val quote: String)

/** Why the answer is "not in your notes". The words for each live in strings.xml. */
enum class NotFound {
    /** No chunk passed the limit: nothing was sent to the model. */
    NO_CLOSE_NOTE,

    /** The model read the sources and said they don't answer it. */
    NOT_IN_SOURCES,

    /** The model answered, but none of its quotes is really in its source (or the reply was broken). */
    NO_CHECKED_SOURCE,
}

sealed interface NotesAnswer {
    data class Grounded(val text: String, val citations: List<Citation>) : NotesAnswer
    data class NotInNotes(val why: NotFound) : NotesAnswer
}

/** Lower case, and every run of anything that isn't a letter, mark or digit is one space: "Rs. 1,840" is "rs 1 840". */
fun String.plain(): String = lowercase().replace(PLAIN_GAPS, " ").trim()

private val PLAIN_GAPS = Regex("[^\\p{L}\\p{M}\\p{N}]+")
private val PLAIN_KEEP = Regex("[\\p{L}\\p{M}\\p{N}]")

/** Whether [quote] is really in [source]: its title, its date (when it has one) or its chunk. */
fun quoteIn(quote: String, source: Source): Boolean {
    val q = quote.plain()
    val where = listOfNotNull(source.note.title, source.note.date, source.text).joinToString(" ").plain()
    return q.isNotEmpty() && q in where
}

/** The course's checkAnswer: a citation survives only if its source exists and its words are really there. */
fun checkAnswer(raw: RawAnswer?, sources: List<Source>): NotesAnswer {
    if (raw == null) return NotesAnswer.NotInNotes(NotFound.NO_CHECKED_SOURCE)
    if (!raw.found) return NotesAnswer.NotInNotes(NotFound.NOT_IN_SOURCES)
    val real = raw.citations.mapNotNull { c ->
        val source = sources.find { it.number == c.source } ?: return@mapNotNull null
        if (quoteIn(c.quote, source)) Citation(source, c.quote) else null
    }
    return if (real.isEmpty() || raw.answer.isBlank()) NotesAnswer.NotInNotes(NotFound.NO_CHECKED_SOURCE)
    else NotesAnswer.Grounded(raw.answer.trim(), real)
}

// --- 4. Put it together ---

/** What askNotes is doing, for the screen. */
sealed interface AskStage {
    data object Searching : AskStage

    /** The sources are on their way to the model: [notes] different notes in [sources] chunks. */
    data class Reading(val sources: List<Source>) : AskStage {
        val notes: Int get() = sources.distinctBy { it.note.id }.size
    }
}

/**
 * The course's askNotes, with the stage reported through [onStage] and the model call retried on a
 * temporary error ([onRetry] tells the screen). Two ways to say "I don't know": no source (free, no request,
 * works offline) and the model's own "not found" or an answer without a quote that checks out. Offline
 * fails with [AiError.OFFLINE] before the request.
 *
 * [log] gets one line per question for the final check: every hit with its score and whether it passed,
 * then the reply and how many quotes checked out. Only numbers, unless [logText] adds the question, the
 * chunks, the answer and the quotes (the user's own notes: debug builds only).
 */
class NotesAsker(
    private val index: NoteIndex,
    private val notes: NoteStore,
    private val model: NotesModel,
    private val connectivity: Connectivity,
    private val log: (String) -> Unit = {},
    private val logText: Boolean = false,
    private val limit: Float = MIN_SCORE,
) {
    suspend fun ask(
        question: String,
        onStage: (AskStage) -> Unit = {},
        onRetry: (AiError) -> Unit = {},
    ): NotesAnswer {
        onStage(AskStage.Searching)
        var hits = emptyList<Hit>()
        val sources = gather(question, index, notes, limit) { hits = it }
        val found = hits.joinToString { h ->
            "#${h.noteId} ${h.cosine.two()}/${h.words}w ${if (passes(h, limit)) "sent" else "dropped"}"
        }
        log("Ask: limit ${limit.two()}, hits [$found]" + if (logText) " for \"$question\"" else "")
        if (sources.isEmpty()) return NotesAnswer.NotInNotes(NotFound.NO_CLOSE_NOTE).also { log("Ask: nothing sent") }
        if (logText) sources.forEach { log("Ask: [${it.number}] #${it.note.id} ${it.text.replace('\n', '|')}") }
        onStage(AskStage.Reading(sources))
        if (!connectivity.isOnline()) throw AiException(AiError.OFFLINE)
        val raw = withRetry(onRetry = onRetry) { model.answer(buildPrompt(question, sources)) }
        val answer = checkAnswer(raw, sources)
        log(describe(raw, answer, sources.size))
        return answer
    }

    private fun describe(raw: RawAnswer?, answer: NotesAnswer, sent: Int): String {
        val reply = when (raw) {
            null -> "broken JSON"
            else -> "found=${raw.found}, citations ${raw.citations.size}" +
                if (logText) ", answer \"${raw.answer}\", quotes " + raw.citations.joinToString { "[${it.source}] \"${it.quote}\"" } else ""
        }
        val result = when (answer) {
            is NotesAnswer.Grounded -> "grounded, ${answer.citations.size} checked"
            is NotesAnswer.NotInNotes -> "not in notes: ${answer.why}"
        }
        return "Ask: sent $sent chunks, $reply -> $result"
    }
}

private fun Float.two() = "%.2f".format(Locale.US, this)

// --- The quote on the note screen ---

/**
 * Where [quote] sits in [text], matched the [plain] way (case and punctuation ignored), as a range of
 * [text]'s own characters, so the note screen can highlight it. Null when it isn't there.
 */
fun findQuote(text: String, quote: String): IntRange? {
    val q = quote.plain()
    if (q.isEmpty()) return null
    // The plain text, built by hand so every plain character remembers where it came from.
    val plain = StringBuilder()
    val from = ArrayList<Int>()
    var gap = false
    text.forEachIndexed { i, c ->
        if (PLAIN_KEEP.matches(c.toString())) {
            if (gap && plain.isNotEmpty()) {
                plain.append(' ')
                from += i
            }
            gap = false
            c.lowercase().forEach { lower ->
                plain.append(lower)
                from += i
            }
        } else {
            gap = true
        }
    }
    val at = plain.indexOf(q)
    if (at < 0) return null
    return from[at]..from[at + q.length - 1]
}

/**
 * Where [quote] sits across [parts], the note's fields as the screen shows them, in the order the index
 * chunks them (title, text, to-dos): one range per part, null where it isn't. A quote inside one part is
 * found there first. Otherwise it may run across parts, as [quoteIn] lets it ("Plant care Water the
 * monstera"): it is then searched in the parts joined by line breaks and split back, each part getting
 * its own piece.
 */
fun findQuoteAcross(parts: List<String>, quote: String): List<IntRange?> {
    parts.forEachIndexed { i, part ->
        findQuote(part, quote)?.let { range -> return parts.indices.map { if (it == i) range else null } }
    }
    val range = findQuote(parts.joinToString("\n"), quote) ?: return parts.map { null }
    var start = 0
    return parts.map { part ->
        val end = start + part.length // exclusive: the line break after the part
        // Cut to the part, then to its first and last letter or digit: a piece never starts with "• "
        // or ends with the full stop before the next field.
        var from = maxOf(range.first, start) - start
        var to = minOf(range.last, end - 1) - start
        while (from <= to && !PLAIN_KEEP.matches(part[from].toString())) from++
        while (to >= from && !PLAIN_KEEP.matches(part[to].toString())) to--
        val piece = if (from <= to) from..to else null
        start = end + 1
        piece
    }
}

/** Where a cited quote is marked on the note screen, field by field; null where it isn't. */
data class QuoteMarks(
    val title: IntRange? = null,
    val date: IntRange? = null,
    val text: IntRange? = null,
    val todos: IntRange? = null,
)

/**
 * The quote's marks in a note's fields as the screen shows them ([todos] with its bullets). The fields are
 * searched in the order [quoteIn] checks them: title, date, then the chunk, which starts with the title
 * again (title, text, to-dos). So a quote the check accepts is marked even when it runs from the title
 * into the date ("Electricity bill (2026-12-28)", as the prompt shows each source) or into the text.
 */
fun quoteMarks(title: String, date: String?, text: String, todos: String, quote: String): QuoteMarks {
    val (t1, d, t2, x, todo) = findQuoteAcross(listOf(title, date.orEmpty(), title, text, todos), quote)
    return QuoteMarks(title = t1 ?: t2, date = d, text = x, todos = todo)
}

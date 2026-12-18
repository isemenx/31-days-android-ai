package com.isem.thirtyonedaysofandroidai.presentation.yaad

import android.content.res.Configuration
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.isem.thirtyonedaysofandroidai.R
import com.isem.thirtyonedaysofandroidai.domain.DEFAULT_LIMIT
import com.isem.thirtyonedaysofandroidai.domain.Note
import com.isem.thirtyonedaysofandroidai.domain.NoteKind
import com.isem.thirtyonedaysofandroidai.domain.QuoteMarks
import com.isem.thirtyonedaysofandroidai.domain.quoteMarks
import com.isem.thirtyonedaysofandroidai.presentation.components.AppCard
import com.isem.thirtyonedaysofandroidai.presentation.components.AppLabel
import com.isem.thirtyonedaysofandroidai.presentation.components.BackIconButton
import com.isem.thirtyonedaysofandroidai.presentation.components.ErrorCard
import com.isem.thirtyonedaysofandroidai.presentation.theme.ThirtyOneDaysOfAndroidAITheme
import java.util.Locale

/** A score as the course shows it: two decimals. */
internal fun score(value: Float): String = "%.2f".format(Locale.US, value)

/**
 * Day 16, the note screen: the saved note and, under it, "Similar notes": up to three notes close in
 * meaning, with their scores. Scores under the limit ([DEFAULT_LIMIT] until the Meaning lab moves it) are hidden.
 */
@Composable
fun NoteScreen(
    state: NoteUiState,
    adbCommand: String,
    onBack: () -> Unit,
    onZoom: (String) -> Unit,
    onOpenNote: (Long) -> Unit,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
    /** Day 18: the words an Ask answer cited from this note, highlighted where they are. */
    quote: String? = null,
) {
    Column(
        modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            BackIconButton(onClick = onBack, contentDescription = stringResource(R.string.yaad_back))
            Text(
                stringResource(R.string.yaad_note_title),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.semantics { heading() },
            )
        }
        val note = state.note
        when {
            state.gone -> Text(stringResource(R.string.yaad_note_gone), style = MaterialTheme.typography.bodyLarge)
            note != null -> {
                quote?.let { QuoteCard(it) }
                NoteBody(note, onZoom, quote)
                SimilarSection(state.similar, state.limit, adbCommand, onOpenNote, onRefresh)
            }
        }
    }
}

@Composable
private fun NoteBody(note: Note, onZoom: (String) -> Unit, quote: String?) {
    val todosShown = note.todosShown()
    val marks = remember(note, quote) {
        quote?.let { quoteMarks(note.title, note.date, note.text, todosShown, it) } ?: QuoteMarks()
    }
    note.photoPath?.let { path ->
        val photo = rememberPhoto(path, maxSide = 1024)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 120.dp, max = 220.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .clickable(onClickLabel = stringResource(R.string.yaad_photo_cd)) { onZoom(path) },
            contentAlignment = Alignment.Center,
        ) {
            photo?.let {
                Image(it, contentDescription = stringResource(R.string.yaad_photo_cd), contentScale = ContentScale.Fit)
            }
        }
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(highlighted(note.title, marks.title), style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
        KindLabel(note.kind)
    }
    note.date?.let {
        Text(highlighted(it, marks.date), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    note.amount?.let {
        Text(stringResource(R.string.yaad_note_amount, formatAmount(it)), style = MaterialTheme.typography.bodyLarge)
    }
    if (note.todos.isNotBlank()) Labelled(stringResource(R.string.yaad_note_todos), highlighted(todosShown, marks.todos))
    if (note.text.isNotBlank()) Labelled(stringResource(R.string.yaad_note_text), highlighted(note.text, marks.text))
}

/** The to-dos as the screen shows them, one bullet a line. */
private fun Note.todosShown(): String = todos.lines().filter { it.isNotBlank() }.joinToString("\n") { "• $it" }

@Composable
private fun Labelled(label: String, text: AnnotatedString) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(text, style = MaterialTheme.typography.bodyLarge)
    }
}

/** [text] with [range] marked: the cited words, matched like the answer check (case and punctuation ignored). */
@Composable
private fun highlighted(text: String, range: IntRange?): AnnotatedString {
    if (range == null) return AnnotatedString(text)
    val mark = SpanStyle(
        background = MaterialTheme.colorScheme.tertiaryContainer,
        color = MaterialTheme.colorScheme.onTertiaryContainer,
    )
    return buildAnnotatedString {
        append(text)
        addStyle(mark, range.first, range.last + 1)
    }
}

/** The quote the answer used, above the note, so it is clear why the note opened. */
@Composable
private fun QuoteCard(quote: String) {
    AppCard(
        modifier = Modifier.fillMaxWidth(),
        containerColor = MaterialTheme.colorScheme.tertiaryContainer,
        borderColor = MaterialTheme.colorScheme.tertiaryContainer,
        contentPadding = PaddingValues(12.dp),
    ) {
        Text(
            stringResource(R.string.ask_quote_title),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onTertiaryContainer,
        )
        Text(
            "“$quote”",
            style = MaterialTheme.typography.bodyLarge,
            fontStyle = FontStyle.Italic,
            color = MaterialTheme.colorScheme.onTertiaryContainer,
        )
    }
}

@Composable
private fun SimilarSection(
    similar: SimilarState,
    limit: Float,
    adbCommand: String,
    onOpenNote: (Long) -> Unit,
    onRefresh: () -> Unit,
) {
    Column(modifier = Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            stringResource(R.string.yaad_similar_title),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.semantics { heading() },
        )
        Text(
            stringResource(R.string.yaad_similar_hint, score(limit)),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    when (similar) {
        SimilarState.NoModel -> EmbeddingModelMissing(command = adbCommand, onCheckAgain = onRefresh)
        is SimilarState.Working -> Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
            Text(
                stringResource(if (similar.loadingModel) R.string.yaad_similar_loading_model else R.string.yaad_similar_working),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        is SimilarState.Done -> {
            if (similar.notes.isEmpty()) {
                Text(stringResource(R.string.yaad_similar_none, score(limit)), style = MaterialTheme.typography.bodyLarge)
            }
            similar.notes.forEach { (note, value) -> SimilarCard(note, value, onClick = { onOpenNote(note.id) }) }
            if (similar.hidden > 0) {
                Text(
                    stringResource(R.string.yaad_similar_hidden, similar.hidden, score(limit)),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        is SimilarState.Failed -> ErrorCard(text = stringResource(R.string.yaad_similar_failed, similar.reason), onRetry = onRefresh)
    }
}

@Composable
private fun SimilarCard(note: Note, value: Float, onClick: () -> Unit) {
    val scoreCd = stringResource(R.string.yaad_similar_score_cd, score(value))
    AppCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(12.dp), onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            PhotoThumb(path = note.photoPath, kind = note.kind, size = 44)
            Text(
                note.title,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            AppLabel(
                text = score(value),
                fontWeight = FontWeight.Bold,
                modifier = Modifier.semantics { contentDescription = scoreCd },
            )
            Icon(
                painterResource(R.drawable.ic_chevron_right),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

// --- Previews ---

private val previewNote = Note(
    id = 1, kind = NoteKind.BILL, title = "Electricity bill, December", text = "Energy Co.\nAmount due 84.20 EUR\nDue 28.12.2026",
    date = "2026-12-28", amount = 84.2, todos = "Pay the bill", photoPath = null,
)
private val previewSimilar = listOf(
    Note(id = 2, kind = NoteKind.BILL, title = "Water bill, November", text = "", date = null, amount = 31.0, todos = "", photoPath = null) to 0.96f,
    Note(id = 3, kind = NoteKind.OTHER, title = "Gas meter reading", text = "", date = null, amount = null, todos = "", photoPath = null) to 0.86f,
)
private const val PREVIEW_ADB = "adb push embeddinggemma-2-text-270m.litertlm /sdcard/Android/data/com.isem.thirtyonedaysofandroidai/files/"

@Composable
private fun NotePreview(similar: SimilarState) {
    ThirtyOneDaysOfAndroidAITheme { Surface {
        NoteScreen(
            state = NoteUiState(note = previewNote, similar = similar),
            adbCommand = PREVIEW_ADB, onBack = {}, onZoom = {}, onOpenNote = {}, onRefresh = {},
        )
    } }
}

@Preview(name = "Note, similar", showBackground = true, heightDp = 900)
@Preview(name = "Note, similar, dark", showBackground = true, heightDp = 900, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun NoteSimilarPreview() = NotePreview(SimilarState.Done(previewSimilar, hidden = 1))

@Preview(name = "Note, quote from Ask", showBackground = true, heightDp = 900)
@Composable
private fun NoteQuotePreview() {
    ThirtyOneDaysOfAndroidAITheme { Surface {
        NoteScreen(
            state = NoteUiState(note = previewNote, similar = SimilarState.Done(previewSimilar, hidden = 0)),
            adbCommand = PREVIEW_ADB, onBack = {}, onZoom = {}, onOpenNote = {}, onRefresh = {}, quote = "amount due 84.20",
        )
    } }
}

@Preview(name = "Note, quote across title and text", showBackground = true, heightDp = 900)
@Composable
private fun NoteQuoteAcrossPreview() {
    ThirtyOneDaysOfAndroidAITheme { Surface {
        NoteScreen(
            state = NoteUiState(note = previewNote, similar = SimilarState.Done(emptyList(), hidden = 0)),
            adbCommand = PREVIEW_ADB, onBack = {}, onZoom = {}, onOpenNote = {}, onRefresh = {},
            quote = "Electricity bill, December. Energy Co.",
        )
    } }
}

@Preview(name = "Note, quote from the title into the date", showBackground = true, heightDp = 700)
@Composable
private fun NoteQuoteDatePreview() {
    ThirtyOneDaysOfAndroidAITheme { Surface {
        NoteScreen(
            state = NoteUiState(note = previewNote, similar = SimilarState.Done(emptyList(), hidden = 0)),
            adbCommand = PREVIEW_ADB, onBack = {}, onZoom = {}, onOpenNote = {}, onRefresh = {},
            quote = "Electricity bill, December (2026-12-28)",
        )
    } }
}

@Preview(name = "Note, loading the model", showBackground = true, heightDp = 700)
@Composable
private fun NoteLoadingPreview() = NotePreview(SimilarState.Working(loadingModel = true))

@Preview(name = "Note, nothing similar", showBackground = true, heightDp = 700)
@Composable
private fun NoteNonePreview() = NotePreview(SimilarState.Done(emptyList(), hidden = 3))

@Preview(name = "Note, no model", showBackground = true, heightDp = 900, fontScale = 1.5f)
@Composable
private fun NoteNoModelPreview() = NotePreview(SimilarState.NoModel)

@Preview(name = "Note, failed", showBackground = true, heightDp = 700)
@Composable
private fun NoteFailedPreview() = NotePreview(SimilarState.Failed("Failed to initialize the engine"))

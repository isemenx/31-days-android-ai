package com.isem.thirtyonedaysofandroidai.presentation.yaad

import android.content.res.Configuration
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.isem.thirtyonedaysofandroidai.R
import com.isem.thirtyonedaysofandroidai.domain.AiError
import com.isem.thirtyonedaysofandroidai.domain.AskStage
import com.isem.thirtyonedaysofandroidai.domain.Citation
import com.isem.thirtyonedaysofandroidai.domain.NotFound
import com.isem.thirtyonedaysofandroidai.domain.Note
import com.isem.thirtyonedaysofandroidai.domain.NoteKind
import com.isem.thirtyonedaysofandroidai.domain.NotesAnswer
import com.isem.thirtyonedaysofandroidai.domain.Source
import com.isem.thirtyonedaysofandroidai.presentation.components.AppCard
import com.isem.thirtyonedaysofandroidai.presentation.components.AppChip
import com.isem.thirtyonedaysofandroidai.presentation.components.AppCornerShape
import com.isem.thirtyonedaysofandroidai.presentation.components.AppTextField
import com.isem.thirtyonedaysofandroidai.presentation.components.BackIconButton
import com.isem.thirtyonedaysofandroidai.presentation.components.RetryingText
import com.isem.thirtyonedaysofandroidai.presentation.components.SecondaryButton
import com.isem.thirtyonedaysofandroidai.presentation.components.SendIconButton
import com.isem.thirtyonedaysofandroidai.presentation.components.text
import com.isem.thirtyonedaysofandroidai.presentation.theme.ThirtyOneDaysOfAndroidAITheme

/**
 * Day 18, Ask: earlier questions and answers above, the question field at the bottom. A grounded answer
 * shows "From your notes:" with one row per checked quote (tap to open the note with the quote highlighted);
 * "not in your notes" is a calm grey card with the reason and Search instead.
 */
@Composable
fun AskScreen(
    state: AskUiState,
    adbCommand: String,
    onBack: () -> Unit,
    onDraft: (String) -> Unit,
    onSend: () -> Unit,
    onExample: (String) -> Unit,
    onRetry: () -> Unit,
    onOpenCitation: (Citation) -> Unit,
    onSearchInstead: (String) -> Unit,
    onCheckModel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val listState = rememberLazyListState()
    val working = state.status is AskStatus.Working
    // A new answer, a stage or a failure appears at the bottom: keep it in view.
    LaunchedEffect(state.turns.size, state.status) {
        val last = listState.layoutInfo.totalItemsCount - 1
        if (last >= 0 && (state.turns.isNotEmpty() || working)) listState.animateScrollToItem(last)
    }
    Column(modifier = modifier.fillMaxSize().imePadding()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp),
        ) {
            BackIconButton(onClick = onBack, contentDescription = stringResource(R.string.yaad_back))
            Text(
                stringResource(R.string.ask_title),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.semantics { heading() },
            )
        }
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (state.noModel) item { EmbeddingModelMissing(command = adbCommand, onCheckAgain = onCheckModel) }
            if (state.turns.isEmpty() && !working) {
                item {
                    Text(
                        stringResource(R.string.ask_intro),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (!state.noModel) item { Examples(onExample) }
            }
            items(state.turns, key = { it.id }) { turn -> TurnBlock(turn, onOpenCitation, onSearchInstead) }
            when (val status = state.status) {
                is AskStatus.Working -> item(key = "working") {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        QuestionBubble(status.question)
                        Busy(stageText(status.stage))
                        RetryingText(status.retrying)
                    }
                }
                is AskStatus.Failed -> item(key = "failed") { FailedCard(status.error, onRetry) }
                AskStatus.Idle -> Unit
            }
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
        ) {
            AppTextField(
                value = state.draft,
                onValueChange = onDraft,
                label = stringResource(R.string.ask_field),
                maxLines = 4,
                enabled = !state.noModel,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { if (state.canSend) onSend() }),
                modifier = Modifier.weight(1f),
            )
            SendIconButton(onClick = onSend, contentDescription = stringResource(R.string.send), enabled = state.canSend)
        }
    }
}

@Composable
private fun stageText(stage: AskStage?): String = when (stage) {
    is AskStage.Reading -> pluralStringResource(R.plurals.ask_reading, stage.notes, stage.notes)
    AskStage.Searching, null -> stringResource(R.string.ask_searching)
}

@Composable
private fun Examples(onExample: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.ask_examples), style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(R.string.ask_example_1, R.string.ask_example_2, R.string.ask_example_3).forEach { id ->
                val question = stringResource(id)
                AppChip(selected = false, onClick = { onExample(question) }, label = question)
            }
        }
    }
}

@Composable
private fun TurnBlock(turn: AskTurn, onOpenCitation: (Citation) -> Unit, onSearchInstead: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        QuestionBubble(turn.question)
        when (val answer = turn.answer) {
            is NotesAnswer.Grounded -> Grounded(answer, onOpenCitation)
            is NotesAnswer.NotInNotes -> NotInNotes(answer.why, onSearchInstead = { onSearchInstead(turn.question) })
        }
        if (turn.sent > 0) {
            Text(
                pluralStringResource(R.plurals.ask_sent, turn.sent, turn.sent),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** The question, on the right like a sent message. */
@Composable
internal fun QuestionBubble(question: String) {
    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
        Surface(
            shape = AppCornerShape,
            color = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.widthIn(max = 320.dp),
        ) {
            Text(question, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp))
        }
    }
}

@Composable
private fun Grounded(answer: NotesAnswer.Grounded, onOpenCitation: (Citation) -> Unit) {
    AppCard(modifier = Modifier.fillMaxWidth()) {
        Text(answer.text, style = MaterialTheme.typography.bodyLarge)
    }
    Text(
        stringResource(R.string.ask_from_notes),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 4.dp),
    )
    answer.citations.forEach { citation -> CitationRow(citation, onClick = { onOpenCitation(citation) }) }
}

/** The note's title and date, and the quote in italics. The whole row opens the note. */
@Composable
private fun CitationRow(citation: Citation, onClick: () -> Unit) {
    val note = citation.source.note
    AppCard(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(12.dp),
        onClick = onClick,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            PhotoThumb(path = note.photoPath, kind = note.kind, size = 40)
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(note.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                note.date?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text("“${citation.quote}”", style = MaterialTheme.typography.bodyMedium, fontStyle = FontStyle.Italic)
            }
            Icon(
                painterResource(R.drawable.ic_chevron_right),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** A calm grey card: not an error, just an honest "I don't know". */
@Composable
private fun NotInNotes(why: NotFound, onSearchInstead: () -> Unit) {
    AppCard(
        modifier = Modifier.fillMaxWidth(),
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        borderColor = MaterialTheme.colorScheme.outlineVariant,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(stringResource(R.string.ask_not_found_title), style = MaterialTheme.typography.titleMedium)
            Text(
                stringResource(why.text()),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            SecondaryButton(onClick = onSearchInstead, minHeight = 48.dp, modifier = Modifier.padding(top = 4.dp)) {
                Text(stringResource(R.string.ask_search_instead))
            }
        }
    }
}

private fun NotFound.text(): Int = when (this) {
    NotFound.NO_CLOSE_NOTE -> R.string.ask_why_no_close_note
    NotFound.NOT_IN_SOURCES -> R.string.ask_why_not_in_sources
    NotFound.NO_CHECKED_SOURCE -> R.string.ask_why_no_checked_source
}

/** A failed request: the question is back in the field, and Try again sends it. */
@Composable
private fun FailedCard(error: AiError, onRetry: () -> Unit) {
    AppCard(modifier = Modifier.fillMaxWidth(), borderColor = MaterialTheme.colorScheme.error) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                error.text(),
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.weight(1f),
            )
            SecondaryButton(onClick = onRetry, minHeight = 48.dp) { Text(stringResource(R.string.ask_try_again)) }
        }
    }
}

// --- Previews ---

private const val PREVIEW_ADB =
    "adb push embeddinggemma-2-text-270m.litertlm /sdcard/Android/data/com.isem.thirtyonedaysofandroidai/files/"

private val passport = Note(
    id = 1, kind = NoteKind.OTHER, title = "Passport renewal", text = "Bring 2 photos and the old passport. Fee 1,240 UAH.",
    date = "2027-01-15", amount = 1240.0, todos = "Book a slot", photoPath = null,
)
private val receipt = Note(
    id = 2, kind = NoteKind.BILL, title = "ATB receipt", text = "Milk, bread, eggs. Total 312.40",
    date = "2026-12-12", amount = 312.4, todos = "", photoPath = null,
)
private val previewTurns = listOf(
    AskTurn(
        1, "What do I need to renew my passport?",
        NotesAnswer.Grounded(
            "Bring two photos and your old passport, and pay a 1,240 UAH fee.",
            listOf(
                Citation(Source(1, passport, passport.text), "Bring 2 photos and the old passport"),
                Citation(Source(1, passport, passport.text), "Fee 1,240 UAH"),
            ),
        ),
        sent = 3,
    ),
    AskTurn(2, "What is my Wi-Fi password?", NotesAnswer.NotInNotes(NotFound.NO_CLOSE_NOTE), sent = 0),
    AskTurn(3, "How much was milk?", NotesAnswer.NotInNotes(NotFound.NOT_IN_SOURCES), sent = 1),
)

@Composable
private fun AskPreview(state: AskUiState) {
    ThirtyOneDaysOfAndroidAITheme {
        Surface { AskScreen(state, PREVIEW_ADB, {}, {}, {}, {}, {}, {}, {}, {}) }
    }
}

@Preview(name = "Ask, empty", showBackground = true, heightDp = 800)
@Composable
private fun AskEmptyPreview() = AskPreview(AskUiState())

@Preview(name = "Ask, answers", showBackground = true, heightDp = 1100)
@Preview(name = "Ask, answers, dark", showBackground = true, heightDp = 1100, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun AskAnswersPreview() = AskPreview(AskUiState(turns = previewTurns))

@Preview(name = "Ask, large font", showBackground = true, heightDp = 1500, fontScale = 1.5f)
@Composable
private fun AskLargeFontPreview() = AskPreview(AskUiState(turns = previewTurns.take(1)))

@Preview(name = "Ask, reading", showBackground = true, heightDp = 800)
@Composable
private fun AskReadingPreview() = AskPreview(
    AskUiState(
        turns = previewTurns.take(1),
        status = AskStatus.Working(
            "How much was my last receipt?",
            AskStage.Reading(listOf(Source(1, receipt, receipt.text), Source(2, receipt, "Total 312.40"), Source(3, passport, passport.text))),
        ),
    )
)

@Preview(name = "Ask, offline", showBackground = true, heightDp = 800)
@Composable
private fun AskOfflinePreview() = AskPreview(
    AskUiState(draft = "How much was my last receipt?", status = AskStatus.Failed(AiError.OFFLINE))
)

@Preview(name = "Ask, no model", showBackground = true, heightDp = 800)
@Composable
private fun AskNoModelPreview() = AskPreview(AskUiState(noModel = true))

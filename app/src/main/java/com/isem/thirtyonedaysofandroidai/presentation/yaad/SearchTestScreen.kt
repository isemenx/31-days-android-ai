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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.isem.thirtyonedaysofandroidai.R
import com.isem.thirtyonedaysofandroidai.domain.CHUNK_SIZES
import com.isem.thirtyonedaysofandroidai.domain.Note
import com.isem.thirtyonedaysofandroidai.domain.NoteKind
import com.isem.thirtyonedaysofandroidai.domain.ProbeResult
import com.isem.thirtyonedaysofandroidai.domain.SearchMode
import com.isem.thirtyonedaysofandroidai.domain.SearchProbe
import com.isem.thirtyonedaysofandroidai.domain.SearchRun
import com.isem.thirtyonedaysofandroidai.presentation.components.AppCard
import com.isem.thirtyonedaysofandroidai.presentation.components.AppChip
import com.isem.thirtyonedaysofandroidai.presentation.components.AppTextField
import com.isem.thirtyonedaysofandroidai.presentation.components.BackIconButton
import com.isem.thirtyonedaysofandroidai.presentation.components.ErrorCard
import com.isem.thirtyonedaysofandroidai.presentation.components.PlainIconButton
import com.isem.thirtyonedaysofandroidai.presentation.components.PrimaryButton
import com.isem.thirtyonedaysofandroidai.presentation.components.SecondaryButton
import com.isem.thirtyonedaysofandroidai.presentation.components.TonalButton
import com.isem.thirtyonedaysofandroidai.presentation.theme.ThirtyOneDaysOfAndroidAITheme
import java.util.Locale

/**
 * Test my search: the questions with their notes, the chunk size with Rebuild index, Run, the
 * Words / Meaning / Both table with Recall@5 and ms per search, and the questions that failed.
 */
@Composable
fun SearchTestScreen(
    state: SearchTestUiState,
    adbCommand: String,
    onBack: () -> Unit,
    onQuestion: (String) -> Unit,
    onPickNote: (Long) -> Unit,
    onAdd: () -> Unit,
    onDelete: (Long) -> Unit,
    onChunkSize: (Int) -> Unit,
    onRebuild: () -> Unit,
    onRun: () -> Unit,
    onCheckModel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BackIconButton(onClick = onBack, contentDescription = stringResource(R.string.yaad_back))
                Text(
                    stringResource(R.string.search_test_title),
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.semantics { heading() },
                )
            }
        }
        item {
            Text(
                stringResource(R.string.search_test_intro),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (state.noModel) {
            item { EmbeddingModelMissing(command = adbCommand, onCheckAgain = onCheckModel) }
        }
        item { ChunkCard(state, onChunkSize, onRebuild) }

        item { Heading(stringResource(R.string.search_test_questions)) }
        if (state.probes.isEmpty()) {
            item {
                Text(
                    stringResource(R.string.search_test_none),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        items(state.probes, key = { it.id }) { probe -> ProbeRow(probe, state.title(probe.noteId), onDelete) }
        item { AddQuestion(state, onQuestion, onPickNote, onAdd) }

        item {
            PrimaryButton(onClick = onRun, enabled = state.canRun, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.search_test_run))
            }
        }
        if (state.running) item { Busy(stringResource(R.string.search_test_running, state.done, state.total)) }
        state.error?.let { item { ErrorCard(text = stringResource(R.string.search_test_run_failed, it), onRetry = onRun) } }
        if (state.runs.isNotEmpty()) {
            item { ResultsTable(state.runs, state.runChunkSize ?: state.chunkSize, state.probes.size) }
            item { Heading(stringResource(R.string.search_test_failed)) }
            val failed = state.runs.filter { it.failed.isNotEmpty() }
            if (failed.isEmpty()) {
                item { Text(stringResource(R.string.search_test_failed_none), style = MaterialTheme.typography.bodyMedium) }
            }
            failed.forEach { run ->
                item(key = "mode-${run.mode}") {
                    Text(run.mode.label(), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                }
                items(run.failed, key = { "${run.mode}-${it.probe.id}" }) { result -> FailedRow(result, state) }
            }
        }
    }
}

@Composable
private fun Heading(text: String) {
    Text(text, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp).semantics { heading() })
}

@Composable
private fun ChunkCard(state: SearchTestUiState, onChunkSize: (Int) -> Unit, onRebuild: () -> Unit) {
    AppCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.search_test_chunk), style = MaterialTheme.typography.titleMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                CHUNK_SIZES.forEach { size ->
                    AppChip(
                        selected = size == state.chunkSize,
                        onClick = { onChunkSize(size) },
                        label = "%,d".format(Locale.US, size),
                        enabled = !state.running && !state.noModel,
                    )
                }
            }
            Text(
                pluralStringResource(R.plurals.search_test_chunks, state.chunks, state.chunks),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (state.indexing) Busy(stringResource(R.string.search_indexing))
            TonalButton(
                onClick = onRebuild,
                icon = painterResource(R.drawable.ic_history),
                enabled = !state.running && !state.indexing && !state.noModel,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(R.string.search_test_rebuild))
            }
        }
    }
}

@Composable
private fun ProbeRow(probe: SearchProbe, answer: String?, onDelete: (Long) -> Unit) {
    AppCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(probe.question, style = MaterialTheme.typography.bodyLarge)
                Text(
                    stringResource(R.string.search_test_answer, answer ?: "–"),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            PlainIconButton(
                onClick = { onDelete(probe.id) },
                painter = painterResource(R.drawable.ic_close),
                contentDescription = stringResource(R.string.search_test_delete),
            )
        }
    }
}

@Composable
private fun AddQuestion(
    state: SearchTestUiState,
    onQuestion: (String) -> Unit,
    onPickNote: (Long) -> Unit,
    onAdd: () -> Unit,
) {
    if (state.notes.isEmpty()) {
        Text(
            stringResource(R.string.search_test_need_note),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        AppTextField(
            value = state.question,
            onValueChange = onQuestion,
            label = stringResource(R.string.search_test_question),
            maxLines = 3,
            modifier = Modifier.fillMaxWidth(),
        )
        NotePicker(state.notes, state.pickedNote, onPickNote)
        TonalButton(
            onClick = onAdd,
            icon = painterResource(R.drawable.ic_add),
            enabled = state.canAdd,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(stringResource(R.string.search_test_add))
        }
    }
}

@Composable
private fun NotePicker(notes: List<Note>, picked: Long?, onPick: (Long) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val title = notes.firstOrNull { it.id == picked }?.title
    Box {
        SecondaryButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth()) {
            Text(
                title ?: stringResource(R.string.search_test_pick),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            notes.forEach { note ->
                DropdownMenuItem(
                    text = { Text(note.title, maxLines = 2, overflow = TextOverflow.Ellipsis) },
                    onClick = { open = false; onPick(note.id) },
                )
            }
        }
    }
}

@Composable
private fun ResultsTable(runs: List<SearchRun>, chunkSize: Int, questions: Int) {
    AppCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                stringResource(R.string.search_test_results, chunkSize),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.semantics { heading() },
            )
            TableRow(
                stringResource(R.string.search_test_mode),
                stringResource(R.string.search_test_recall),
                stringResource(R.string.search_test_ms),
                header = true,
            )
            val best = runs.maxOf { it.recall }
            runs.forEach { run ->
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                TableRow(
                    run.mode.label(),
                    "%.1f · %s".format(Locale.US, run.recall, stringResource(R.string.search_test_found, run.found, questions)),
                    run.msPerSearch.toString(),
                    bold = run.recall == best,
                )
            }
        }
    }
}

@Composable
private fun TableRow(a: String, b: String, c: String, header: Boolean = false, bold: Boolean = false) {
    val style = if (header) MaterialTheme.typography.labelLarge else MaterialTheme.typography.bodyLarge
    val color = if (header) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface
    val weight = if (bold) FontWeight.Bold else null
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(a, style = style, color = color, fontWeight = weight, modifier = Modifier.weight(1f))
        Text(b, style = style, color = color, fontWeight = weight, modifier = Modifier.weight(1.4f))
        Text(c, style = style, color = color, fontWeight = weight, modifier = Modifier.weight(0.8f))
    }
}

@Composable
private fun FailedRow(result: ProbeResult, state: SearchTestUiState) {
    AppCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(12.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(result.probe.question, style = MaterialTheme.typography.bodyLarge)
            Text(
                stringResource(R.string.search_test_answer, state.title(result.probe.noteId) ?: "–"),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                if (result.top.isEmpty()) stringResource(R.string.search_test_top_none)
                else stringResource(R.string.search_test_top, result.top.distinct().joinToString(", ") { state.title(it) ?: "#$it" }),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

// --- Previews ---

private const val PREVIEW_COMMAND =
    "adb push embeddinggemma-2-text-270m.litertlm /sdcard/Android/data/com.isem.thirtyonedaysofandroidai/files/"

private fun previewNote(id: Long, title: String) =
    Note(id = id, kind = NoteKind.OTHER, title = title, text = "", date = null, amount = null, todos = "", photoPath = null)

private val previewNotes = listOf(previewNote(1, "Dentist"), previewNote(2, "Electricity bill, December"), previewNote(3, "Groceries"))
private val previewProbes = listOf(
    SearchProbe(1, "When do I see the doctor?", 1),
    SearchProbe(2, "How much is the power bill?", 2),
    SearchProbe(3, "What food do I need?", 3),
)

private fun previewRun(mode: SearchMode, found: Int, ms: Long) = SearchRun(
    mode = mode,
    recall = found / 3f,
    msPerSearch = ms,
    results = previewProbes.mapIndexed { i, p -> ProbeResult(p, if (i < found) listOf(p.noteId) else listOf(1L), i < found) },
)

private val previewState = SearchTestUiState(
    probes = previewProbes,
    notes = previewNotes,
    chunks = 7,
    runs = listOf(previewRun(SearchMode.WORDS, 1, 38), previewRun(SearchMode.MEANING, 2, 41), previewRun(SearchMode.BOTH, 3, 43)),
    runChunkSize = 600,
)

@Composable
private fun TestPreview(state: SearchTestUiState) {
    ThirtyOneDaysOfAndroidAITheme {
        Surface { SearchTestScreen(state, PREVIEW_COMMAND, {}, {}, {}, {}, {}, {}, {}, {}, {}) }
    }
}

@Preview(name = "Test, results", showBackground = true, heightDp = 1600)
@Preview(name = "Test, results, dark", showBackground = true, heightDp = 1600, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun TestResultsPreview() = TestPreview(previewState)

@Preview(name = "Test, large font", showBackground = true, heightDp = 2200, fontScale = 1.5f)
@Composable
private fun TestLargeFontPreview() = TestPreview(previewState)

@Preview(name = "Test, empty, indexing", showBackground = true, heightDp = 900)
@Composable
private fun TestEmptyPreview() = TestPreview(SearchTestUiState(notes = previewNotes, indexing = true, question = "Where is my passport?"))

@Preview(name = "Test, running", showBackground = true, heightDp = 1000)
@Composable
private fun TestRunningPreview() = TestPreview(previewState.copy(runs = emptyList(), running = true, done = 4))

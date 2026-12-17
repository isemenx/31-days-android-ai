package com.isem.thirtyonedaysofandroidai.presentation.yaad

import android.content.res.Configuration
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.isem.thirtyonedaysofandroidai.R
import com.isem.thirtyonedaysofandroidai.domain.Hit
import com.isem.thirtyonedaysofandroidai.domain.Note
import com.isem.thirtyonedaysofandroidai.domain.NoteKind
import com.isem.thirtyonedaysofandroidai.domain.SearchMode
import com.isem.thirtyonedaysofandroidai.presentation.components.AppCard
import com.isem.thirtyonedaysofandroidai.presentation.components.AppChip
import com.isem.thirtyonedaysofandroidai.presentation.components.AppTextField
import com.isem.thirtyonedaysofandroidai.presentation.components.BackIconButton
import com.isem.thirtyonedaysofandroidai.presentation.components.ErrorCard
import com.isem.thirtyonedaysofandroidai.presentation.components.TonalButton
import com.isem.thirtyonedaysofandroidai.presentation.theme.ThirtyOneDaysOfAndroidAITheme

/**
 * Search: a field that waits 300 ms, Words / Meaning / Both, and one card per note
 * with its best chunk and a "meaning 0.62 · 2 words" line. Tap a card to open the note.
 */
@Composable
fun SearchScreen(
    state: SearchUiState,
    adbCommand: String,
    onBack: () -> Unit,
    onQuery: (String) -> Unit,
    onMode: (SearchMode) -> Unit,
    onOpenNote: (Long) -> Unit,
    onOpenTest: () -> Unit,
    onCheckModel: () -> Unit,
    onRetry: () -> Unit,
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
                    stringResource(R.string.search_title),
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.semantics { heading() },
                )
            }
        }
        item {
            Text(
                stringResource(R.string.search_intro),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        item {
            TonalButton(
                onClick = onOpenTest,
                icon = painterResource(R.drawable.ic_checklist),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(R.string.search_test_open))
            }
        }
        if (state.noModel) {
            item { EmbeddingModelMissing(command = adbCommand, onCheckAgain = onCheckModel) }
        }
        item {
            AppTextField(
                value = state.query,
                onValueChange = onQuery,
                label = stringResource(R.string.search_field),
                maxLines = 2,
                enabled = !state.noModel,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        item { ModeChips(state.mode, onMode) }
        if (state.indexing) item { Busy(stringResource(R.string.search_indexing)) }
        state.error?.let { item { ErrorCard(text = stringResource(R.string.search_failed, it), onRetry = onRetry) } }
        when {
            state.results.isNotEmpty() -> items(state.results, key = { it.note.id }) { result ->
                ResultCard(result, onClick = { onOpenNote(result.note.id) })
            }
            state.searching -> item { Busy(stringResource(R.string.search_searching)) }
            state.searched && state.error == null -> item {
                Text(
                    stringResource(R.string.search_empty),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 24.dp),
                )
            }
        }
    }
}

@Composable
private fun ModeChips(mode: SearchMode, onMode: (SearchMode) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SearchMode.entries.forEach { m ->
            AppChip(selected = m == mode, onClick = { onMode(m) }, label = m.label())
        }
    }
}

@Composable
internal fun SearchMode.label(): String = stringResource(
    when (this) {
        SearchMode.WORDS -> R.string.search_mode_words
        SearchMode.MEANING -> R.string.search_mode_meaning
        SearchMode.BOTH -> R.string.search_mode_both
    }
)

@Composable
internal fun Busy(text: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
        Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun ResultCard(result: SearchResult, onClick: () -> Unit) {
    val note = result.note
    AppCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(12.dp), onClick = onClick) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                PhotoThumb(path = note.photoPath, kind = note.kind, size = 40)
                Column(modifier = Modifier.weight(1f)) {
                    Text(note.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    note.date?.let {
                        Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            Text(
                result.hit.text,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                stringResource(
                    R.string.search_hit_line,
                    stringResource(R.string.search_meaning, score(result.hit.cosine)),
                    pluralStringResource(R.plurals.search_words, result.hit.words, result.hit.words),
                ),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

// --- Previews ---

private const val PREVIEW_COMMAND =
    "adb push embeddinggemma-2-text-270m.litertlm /sdcard/Android/data/com.isem.thirtyonedaysofandroidai/files/"

private fun previewNote(id: Long, title: String, date: String?) =
    Note(id = id, kind = NoteKind.OTHER, title = title, text = "", date = date, amount = null, todos = "", photoPath = null)

private val previewResults = listOf(
    SearchResult(previewNote(1, "Dentist", "2026-12-18"), Hit(1, "Dentist\nDr. Koval at 5 on Friday, bring the X-ray", 0.71f, 1)),
    SearchResult(
        previewNote(2, "Electricity bill, December", "2026-12-28"),
        Hit(2, "Energy Co.\nAmount due 84.20 EUR\nDue 28.12.2026. Pay before the end of the month or a late fee applies.", 0.58f, 0),
    ),
    SearchResult(previewNote(3, "Groceries", null), Hit(3, "Buy milk and eggs", 0.44f, 0)),
)

@Composable
private fun SearchPreview(state: SearchUiState) {
    ThirtyOneDaysOfAndroidAITheme {
        Surface { SearchScreen(state, PREVIEW_COMMAND, {}, {}, {}, {}, {}, {}, {}) }
    }
}

@Preview(name = "Search, results", showBackground = true, heightDp = 900)
@Preview(name = "Search, results, dark", showBackground = true, heightDp = 900, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun SearchResultsPreview() {
    SearchPreview(SearchUiState(query = "when is the doctor", results = previewResults, searched = true))
}

@Preview(name = "Search, large font", showBackground = true, heightDp = 1200, fontScale = 1.5f)
@Composable
private fun SearchLargeFontPreview() {
    SearchPreview(SearchUiState(query = "when is the doctor", results = previewResults, searched = true))
}

@Preview(name = "Search, indexing, nothing found", showBackground = true)
@Composable
private fun SearchEmptyPreview() {
    SearchPreview(SearchUiState(query = "passport", mode = SearchMode.WORDS, searched = true, indexing = true))
}

@Preview(name = "Search, no model", showBackground = true, heightDp = 800)
@Composable
private fun SearchNoModelPreview() {
    SearchPreview(SearchUiState(noModel = true))
}

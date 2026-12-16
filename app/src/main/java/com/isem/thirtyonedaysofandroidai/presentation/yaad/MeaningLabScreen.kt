package com.isem.thirtyonedaysofandroidai.presentation.yaad

import android.content.res.Configuration
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.isem.thirtyonedaysofandroidai.R
import com.isem.thirtyonedaysofandroidai.domain.ScoredPair
import com.isem.thirtyonedaysofandroidai.domain.gap
import com.isem.thirtyonedaysofandroidai.presentation.components.AppCard
import com.isem.thirtyonedaysofandroidai.presentation.components.AppTextField
import com.isem.thirtyonedaysofandroidai.presentation.components.BackIconButton
import com.isem.thirtyonedaysofandroidai.presentation.components.CommandBox
import com.isem.thirtyonedaysofandroidai.presentation.components.ErrorCard
import com.isem.thirtyonedaysofandroidai.presentation.components.PrimaryButton
import com.isem.thirtyonedaysofandroidai.presentation.components.SecondaryButton
import com.isem.thirtyonedaysofandroidai.presentation.components.TextLinkButton
import com.isem.thirtyonedaysofandroidai.presentation.components.TonalButton
import com.isem.thirtyonedaysofandroidai.presentation.theme.ThirtyOneDaysOfAndroidAITheme

/**
 * Day 16, the Meaning lab: two sentences, Compare, the score as a number and a bar from 0 to 1, the
 * history highest score first with a "Same meaning" switch, and the lowest same and highest different.
 */
@Composable
fun MeaningLabScreen(
    state: MeaningLabUiState,
    adbCommand: String,
    onBack: () -> Unit,
    onA: (String) -> Unit,
    onB: (String) -> Unit,
    onCompare: () -> Unit,
    onRunTestPairs: () -> Unit,
    onSame: (Long, Boolean) -> Unit,
    onClear: () -> Unit,
    onCheckModel: () -> Unit,
    onRetry: () -> Unit,
    onLimit: (Float) -> Unit,
    onUseSuggestedLimit: () -> Unit,
    onRescoreAll: () -> Unit,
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
                    stringResource(R.string.meaning_title),
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.semantics { heading() },
                )
            }
        }
        item {
            Text(
                stringResource(R.string.meaning_intro),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (state.noModel) {
            item { EmbeddingModelMissing(command = adbCommand, onCheckAgain = onCheckModel) }
        }
        item {
            AppTextField(
                value = state.a,
                onValueChange = onA,
                label = stringResource(R.string.meaning_first),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        item {
            AppTextField(
                value = state.b,
                onValueChange = onB,
                label = stringResource(R.string.meaning_second),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        item {
            PrimaryButton(onClick = onCompare, enabled = state.canCompare, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.meaning_compare))
            }
        }
        state.work?.let { work -> item { Working(state, work) } }
        state.error?.let { item { ErrorCard(text = stringResource(R.string.meaning_failed, it), onRetry = onRetry) } }
        state.score?.let { item { ScoreCard(it) } }
        item {
            TonalButton(
                onClick = onRunTestPairs,
                icon = painterResource(R.drawable.ic_compare),
                enabled = state.work == null,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(R.string.meaning_run_pairs))
            }
        }
        item { LimitCard(state, onLimit, onUseSuggestedLimit) }
        item {
            Text(
                stringResource(R.string.meaning_history),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(top = 8.dp).semantics { heading() },
            )
        }
        if (state.history.isEmpty()) {
            item {
                Text(
                    stringResource(R.string.meaning_history_empty),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            items(state.history, key = { it.id }) { pair -> PairRow(pair, onSame) }
            item { GapCard(state) }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    TextLinkButton(onClick = onRescoreAll, enabled = state.work == null) {
                        Text(stringResource(R.string.meaning_rescore))
                    }
                    TextLinkButton(onClick = onClear, enabled = state.work == null) {
                        Text(stringResource(R.string.meaning_clear))
                    }
                }
            }
        }
    }
}

@Composable
private fun Working(state: MeaningLabUiState, work: LabWork) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
        Text(
            when {
                state.loadingModel -> stringResource(R.string.yaad_similar_loading_model)
                work == LabWork.TEST_PAIRS -> stringResource(R.string.meaning_running_pairs, state.done, state.total)
                work == LabWork.RESCORE -> stringResource(R.string.meaning_rescoring, state.done, state.total)
                else -> stringResource(R.string.yaad_similar_working)
            },
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}

/** The score as a number and a bar from 0 to 1. A negative score shows an empty bar. */
@Composable
private fun ScoreCard(value: Float) {
    AppCard(modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.meaning_score), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            Text(score(value), style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold)
        }
        LinearProgressIndicator(
            progress = { value.coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp).heightIn(min = 8.dp),
            drawStopIndicator = {},
        )
    }
}

@Composable
private fun PairRow(pair: ScoredPair, onSame: (Long, Boolean) -> Unit) {
    AppCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(12.dp)) {
        Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(score(pair.score), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(pair.a, style = MaterialTheme.typography.bodyLarge)
                Text(pair.b, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), color = MaterialTheme.colorScheme.outlineVariant)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .toggleable(value = pair.same, role = Role.Switch, onValueChange = { onSame(pair.id, it) }),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(stringResource(R.string.meaning_same), style = MaterialTheme.typography.bodyLarge)
            Switch(checked = pair.same, onCheckedChange = null)
        }
    }
}

/**
 * The limit Similar notes uses, on a slider from 0 to 1 in hundredths, kept between launches. "Use the
 * suggested limit" puts it in the middle of the gap.
 */
@Composable
private fun LimitCard(state: MeaningLabUiState, onLimit: (Float) -> Unit, onUseSuggested: () -> Unit) {
    AppCard(modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.meaning_limit), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            Text(score(state.limit), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        }
        Text(
            stringResource(R.string.meaning_limit_hint),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        val limitCd = stringResource(R.string.meaning_limit)
        Slider(
            value = state.limit,
            onValueChange = onLimit,
            valueRange = 0f..1f,
            modifier = Modifier.fillMaxWidth().semantics { contentDescription = limitCd },
        )
        state.offeredLimit?.let { suggested ->
            TextLinkButton(onClick = onUseSuggested) {
                Text(stringResource(R.string.meaning_use_suggested, score(suggested)))
            }
        }
    }
}

/** At the bottom: the lowest "same" and the highest "different". A clear gap is where the limit goes. */
@Composable
private fun GapCard(state: MeaningLabUiState) {
    val gap = state.gap
    AppCard(
        modifier = Modifier.fillMaxWidth(),
        borderColor = if (gap.isClear) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
    ) {
        GapLine(stringResource(R.string.meaning_lowest_same), gap.lowestSame)
        GapLine(stringResource(R.string.meaning_highest_diff), gap.highestDiff)
        val middle = gap.middle
        Text(
            when {
                middle == null -> stringResource(R.string.meaning_gap_wait)
                gap.isClear -> stringResource(R.string.meaning_gap_clear, score(middle))
                else -> stringResource(R.string.meaning_gap_overlap)
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 8.dp),
        )
    }
}

@Composable
private fun GapLine(label: String, value: Float?) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Text(value?.let(::score) ?: "–", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
    }
}

/** No model file: the adb command instead of a crash. Shared by the note screen and the lab. */
@Composable
internal fun EmbeddingModelMissing(command: String, onCheckAgain: () -> Unit) {
    AppCard(modifier = Modifier.fillMaxWidth(), borderColor = MaterialTheme.colorScheme.error) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.meaning_no_model_title), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.meaning_no_model_body), style = MaterialTheme.typography.bodyMedium)
            CommandBox(command)
            SecondaryButton(onClick = onCheckAgain, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.meaning_check_again))
            }
        }
    }
}

// --- Previews ---

private const val PREVIEW_COMMAND =
    "adb push embeddinggemma-2-text-270m.litertlm /sdcard/Android/data/com.isem.thirtyonedaysofandroidai/files/"

private val previewHistory = listOf(
    ScoredPair(1, "Buy milk and eggs", "Grocery list", 0.74f, same = true),
    ScoredPair(2, "Dentist at 5 on Friday", "Doctor visit this week", 0.68f, same = true),
    ScoredPair(3, "Pay the rent", "Don't pay the rent", 0.91f, same = false),
    ScoredPair(4, "Buy milk and eggs", "Fix the login crash", 0.21f, same = false),
).sortedByDescending { it.score }

@Composable
private fun LabPreview(state: MeaningLabUiState) {
    ThirtyOneDaysOfAndroidAITheme {
        Surface {
            MeaningLabScreen(state, PREVIEW_COMMAND, {}, {}, {}, {}, {}, { _, _ -> }, {}, {}, {}, {}, {}, {})
        }
    }
}

@Preview(name = "Lab, history", showBackground = true, heightDp = 1400)
@Preview(name = "Lab, history, dark", showBackground = true, heightDp = 1400, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun LabHistoryPreview() = LabPreview(
    MeaningLabUiState(
        a = "Dentist at 5 on Friday", b = "Doctor visit this week", score = 0.68f,
        history = previewHistory, gap = previewHistory.gap(),
    )
)

@Preview(name = "Lab, empty", showBackground = true, heightDp = 800)
@Composable
private fun LabEmptyPreview() = LabPreview(MeaningLabUiState())

@Preview(name = "Lab, loading the model", showBackground = true, heightDp = 800)
@Composable
private fun LabLoadingPreview() = LabPreview(
    MeaningLabUiState(a = "Pay the rent", b = "Don't pay the rent", work = LabWork.COMPARE, loadingModel = true)
)

@Preview(name = "Lab, test pairs", showBackground = true, heightDp = 800)
@Composable
private fun LabTestPairsPreview() = LabPreview(MeaningLabUiState(work = LabWork.TEST_PAIRS, done = 5))

@Preview(name = "Lab, no model", showBackground = true, heightDp = 1100, fontScale = 1.5f)
@Composable
private fun LabNoModelPreview() = LabPreview(MeaningLabUiState(noModel = true))

@Preview(name = "Lab, clear gap", showBackground = true, heightDp = 1200, widthDp = 840)
@Composable
private fun LabClearGapPreview() {
    val pairs = previewHistory.filterNot { it.id == 3L }
    LabPreview(MeaningLabUiState(history = pairs, gap = pairs.gap()))
}

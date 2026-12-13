package com.isem.thirtyonedaysofandroidai.presentation.harness

import android.content.ClipData
import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.isem.thirtyonedaysofandroidai.R
import com.isem.thirtyonedaysofandroidai.domain.EngineReport
import com.isem.thirtyonedaysofandroidai.domain.HarnessColumn
import com.isem.thirtyonedaysofandroidai.domain.ModelFile
import com.isem.thirtyonedaysofandroidai.domain.RunResult
import com.isem.thirtyonedaysofandroidai.domain.Where
import com.isem.thirtyonedaysofandroidai.presentation.components.AppCard
import com.isem.thirtyonedaysofandroidai.presentation.components.PrimaryButton
import com.isem.thirtyonedaysofandroidai.presentation.components.SecondaryButton
import com.isem.thirtyonedaysofandroidai.presentation.components.StepIconButton
import com.isem.thirtyonedaysofandroidai.presentation.components.StopIconButton
import com.isem.thirtyonedaysofandroidai.presentation.share.shareTextFile
import com.isem.thirtyonedaysofandroidai.presentation.theme.ThirtyOneDaysOfAndroidAITheme
import kotlinx.coroutines.launch
import org.koin.androidx.compose.koinViewModel
import java.io.File
import java.util.Locale

@Composable
fun HarnessRoot(viewModel: HarnessViewModel = koinViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    HarnessScreen(
        state = state,
        onToggle = viewModel::toggle,
        onRefresh = viewModel::refresh,
        onRunsChange = viewModel::setRuns,
        onRun = viewModel::runHarness,
        onStop = viewModel::stop,
    )
}

/** Day 13: the engines and runs per task, Run harness with its step and Stop, then the report per task. */
@Composable
fun HarnessScreen(
    state: HarnessUiState,
    onToggle: (HarnessOption) -> Unit,
    onRefresh: () -> Unit,
    onRunsChange: (Int) -> Unit,
    onRun: () -> Unit,
    onStop: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // A run takes minutes: the screen stays on while it goes, so the phone doesn't sleep mid-run.
    if (state.isRunning) {
        val view = LocalView.current
        DisposableEffect(view) {
            view.keepScreenOn = true
            onDispose { view.keepScreenOn = false }
        }
    }
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            text = stringResource(R.string.harness_title),
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.semantics { heading() },
        )
        Text(
            text = stringResource(R.string.harness_intro),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        EnginesCard(state = state, onToggle = onToggle, onRefresh = onRefresh, onRunsChange = onRunsChange)
        if (state.isRunning) {
            Running(step = state.progress.orEmpty(), onStop = onStop)
        } else {
            PrimaryButton(onClick = onRun, enabled = state.canRun, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.harness_run))
            }
        }
        if (state.stopped && !state.isRunning) {
            Text(
                text = stringResource(R.string.harness_stopped),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (state.reports.isNotEmpty()) {
            ColdStarts(state.reports)
            state.tables.forEach { TaskCard(it) }
            CsvButtons(csv = state.csv, enabled = !state.isRunning)
        }
    }
}

@Composable
private fun EnginesCard(
    state: HarnessUiState,
    onToggle: (HarnessOption) -> Unit,
    onRefresh: () -> Unit,
    onRunsChange: (Int) -> Unit,
) {
    AppCard(modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.harness_engines), style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.size(4.dp))
        state.options.forEach { option ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .toggleable(
                        value = option.checked,
                        enabled = !state.isRunning,
                        role = Role.Checkbox,
                        onValueChange = { onToggle(option) },
                    ),
            ) {
                // The row handles the tap, so the box itself stays out of the accessibility tree.
                Checkbox(checked = option.checked, onCheckedChange = null, enabled = !state.isRunning)
                Spacer(Modifier.width(12.dp))
                Text(
                    text = option.label,
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.weight(1f),
                )
                option.model?.let {
                    Text(
                        text = stringResource(R.string.bench_file_size, it.sizeMb),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        if (state.options.none { it.where == Where.DEVICE }) {
            Spacer(Modifier.size(8.dp))
            Text(
                text = stringResource(R.string.harness_no_models),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.size(8.dp))
            SecondaryButton(onClick = onRefresh, enabled = !state.isRunning, minHeight = 48.dp) {
                Text(stringResource(R.string.harness_check_again))
            }
        }
        Spacer(Modifier.size(8.dp))
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Spacer(Modifier.size(8.dp))
        RunsStepper(runs = state.runsPerTask, enabled = !state.isRunning, onRunsChange = onRunsChange)
    }
}

/** "Runs per task" with − and +, from [MIN_RUNS] to [MAX_RUNS]. */
@Composable
private fun RunsStepper(runs: Int, enabled: Boolean, onRunsChange: (Int) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = stringResource(R.string.harness_runs),
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.weight(1f),
        )
        StepIconButton(
            onClick = { onRunsChange(runs - 1) },
            painter = painterResource(R.drawable.ic_remove),
            contentDescription = stringResource(R.string.harness_runs_fewer),
            enabled = enabled && runs > MIN_RUNS,
        )
        Text(
            text = runs.toString(),
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier
                .padding(horizontal = 12.dp)
                .semantics { liveRegion = LiveRegionMode.Polite },
        )
        StepIconButton(
            onClick = { onRunsChange(runs + 1) },
            painter = painterResource(R.drawable.ic_add),
            contentDescription = stringResource(R.string.harness_runs_more),
            enabled = enabled && runs < MAX_RUNS,
        )
    }
}

@Composable
private fun Running(step: String, onStop: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
        Text(text = step, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        StopIconButton(onClick = onStop, contentDescription = stringResource(R.string.harness_stop))
    }
}

/** Each engine's prepare() time: loading the model on the phone, nothing for the cloud. */
@Composable
private fun ColdStarts(reports: List<EngineReport>) {
    AppCard(modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.harness_cold_start), style = MaterialTheme.typography.titleMedium)
        reports.forEach { report ->
            Spacer(Modifier.size(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(text = report.engine, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = report.prepareError?.let { stringResource(R.string.harness_not_ready, it) }
                        ?: stringResource(R.string.harness_ms, report.prepareMs),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = if (report.prepareError != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}

/**
 * One task: the metric headers, then each engine's name above its four values. The headers carry
 * the units, so the cells are bare numbers. With a large system font four columns don't fit, so
 * each value goes on its own line under its label.
 */
@Composable
private fun TaskCard(table: TaskTable) {
    val dash = "—"
    val stacked = LocalDensity.current.fontScale >= 1.5f
    fun format(value: Long?) = value?.let { String.format(Locale.getDefault(), "%,d", it) } ?: dash
    val labels = listOf(R.string.harness_col_first, R.string.harness_col_speed, R.string.harness_col_total, R.string.harness_col_errors)
        .map { stringResource(it) }
    AppCard(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = stringResource(R.string.harness_task, table.task),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.semantics { heading() },
        )
        if (!stacked) {
            Spacer(Modifier.size(8.dp))
            MetricsRow {
                labels.forEachIndexed { i, label ->
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(WEIGHTS[i]),
                    )
                }
            }
        }
        table.rows.forEachIndexed { index, row ->
            Spacer(Modifier.size(6.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Spacer(Modifier.size(6.dp))
            Text(
                text = row.engine,
                style = MaterialTheme.typography.labelLarge,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.size(4.dp))
            // Only the median is compared; p90 rides along after the slash.
            val first = format(row.ttftMedian).let { median -> if (row.ttftP90 != null) "$median / ${format(row.ttftP90)}" else median }
            val speed = row.tpsMedian?.let { String.format(Locale.getDefault(), "%.1f", it) } ?: dash
            val values: List<@Composable (Modifier) -> Unit> = listOf(
                { m -> Cell(first, best = index in table.best[HarnessColumn.FIRST_TOKEN].orEmpty(), modifier = m) },
                { m -> Cell(speed, best = index in table.best[HarnessColumn.SPEED].orEmpty(), modifier = m) },
                { m -> Cell(format(row.totalMedian), best = index in table.best[HarnessColumn.TOTAL].orEmpty(), modifier = m) },
                { m -> Errors(row.errors, row.runs, m) },
            )
            if (stacked) {
                values.forEachIndexed { i, value ->
                    Text(
                        text = labels[i].replace("\n", ", "),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                    value(Modifier)
                }
            } else {
                MetricsRow { values.forEachIndexed { i, value -> value(Modifier.weight(WEIGHTS[i])) } }
            }
        }
    }
}

@Composable
private fun Errors(errors: Int, runs: Int, modifier: Modifier = Modifier) {
    Text(
        text = stringResource(R.string.harness_errors, errors, runs),
        style = MaterialTheme.typography.bodyMedium,
        fontWeight = if (errors > 0) FontWeight.Bold else FontWeight.Normal,
        color = if (errors > 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
        modifier = modifier.padding(horizontal = 4.dp, vertical = 2.dp),
    )
}

/** First token gets the most room: it holds two numbers. */
private val WEIGHTS = listOf(1.6f, 1f, 1.1f, 0.7f)

@Composable
private fun MetricsRow(content: @Composable RowScope.() -> Unit) {
    Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(4.dp), content = content)
}

/** A median; the task's best one is bold and green on a soft green background, as in the Day 11 bench. */
@Composable
private fun Cell(text: String, best: Boolean, modifier: Modifier = Modifier) {
    val bestLabel = stringResource(R.string.harness_best)
    Box(modifier = modifier) {
        if (best) {
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f), MaterialTheme.shapes.small)
                    .padding(horizontal = 4.dp, vertical = 2.dp)
                    .semantics { contentDescription = "$text, $bestLabel" },
            )
        } else {
            Text(text = text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp))
        }
    }
}

@Composable
private fun CsvButtons(csv: String, enabled: Boolean) {
    val context = LocalContext.current
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    val shareTitle = stringResource(R.string.harness_share_title)
    var copied by remember(csv) { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            SecondaryButton(
                onClick = {
                    scope.launch {
                        clipboard.setClipEntry(ClipEntry(ClipData.newPlainText("harness.csv", csv)))
                        copied = true
                    }
                },
                enabled = enabled,
                minHeight = 48.dp,
                modifier = Modifier.weight(1f),
            ) { Text(stringResource(R.string.harness_copy)) }
            SecondaryButton(
                onClick = {
                    scope.launch {
                        shareTextFile(context, csv, folder = "harness", fileName = "harness.csv", mimeType = "text/csv", chooserTitle = shareTitle)
                    }
                },
                enabled = enabled,
                minHeight = 48.dp,
                modifier = Modifier.weight(1f),
            ) { Text(stringResource(R.string.harness_share)) }
        }
        if (copied) {
            Text(
                text = stringResource(R.string.harness_copied),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private fun previewRuns(engine: String, task: String, ttft: Long, total: Long, tps: Double, errors: Int = 0) =
    List(5) { i ->
        RunResult(
            engine = engine, task = task, ttftMs = if (i < errors) null else ttft + i * 40, totalMs = total + i * 90,
            tokensPerSecond = if (i < errors) null else tps, outTokens = 60, error = if (i < errors) "OFFLINE" else null, thermal = 0,
        )
    }

private const val PREVIEW_DEVICE = "Device · gemma-4-E2B-it (GPU)"
private const val PREVIEW_CLOUD = "Cloud · gemini-3.5-flash-lite"

private val previewState = HarnessUiState(
    options = listOf(
        HarnessOption("Device · gemma-4-E2B-it", Where.DEVICE, ModelFile(File("gemma-4-E2B-it.litertlm"), 2_588_147_712)),
        HarnessOption(PREVIEW_CLOUD, Where.CLOUD),
    ),
    reports = listOf(
        EngineReport(
            PREVIEW_DEVICE, Where.DEVICE, 3_120,
            previewRuns(PREVIEW_DEVICE, "short", 420, 1_900, 18.4) + previewRuns(PREVIEW_DEVICE, "summary", 2_300, 9_800, 17.2) +
                previewRuns(PREVIEW_DEVICE, "json", 380, 1_400, 18.9),
        ),
        EngineReport(
            PREVIEW_CLOUD, Where.CLOUD, 0,
            previewRuns(PREVIEW_CLOUD, "short", 1_100, 1_300, 160.0) + previewRuns(PREVIEW_CLOUD, "summary", 1_250, 1_900, 210.0, errors = 1) +
                previewRuns(PREVIEW_CLOUD, "json", 1_050, 1_200, 90.0),
        ),
    ),
)

@Preview(showBackground = true, heightDp = 1600)
@Composable
private fun HarnessScreenResultsPreview() {
    ThirtyOneDaysOfAndroidAITheme { HarnessScreen(previewState, {}, {}, {}, {}, {}) }
}

@Preview(showBackground = true, heightDp = 700)
@Composable
private fun HarnessScreenRunningPreview() {
    ThirtyOneDaysOfAndroidAITheme {
        HarnessScreen(previewState.copy(reports = emptyList(), progress = "Cloud · gemini-3.5-flash-lite · summary · run 3 of 5"), {}, {}, {}, {}, {})
    }
}

@Preview(showBackground = true, heightDp = 700, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun HarnessScreenNoModelDarkPreview() {
    ThirtyOneDaysOfAndroidAITheme {
        HarnessScreen(HarnessUiState(options = previewState.options.drop(1), runsPerTask = MAX_RUNS), {}, {}, {}, {}, {})
    }
}

/** Stopped after the phone, and the model failed to load on another run: the error shows in Cold start. */
@Preview(showBackground = true, heightDp = 1000)
@Composable
private fun HarnessScreenStoppedPreview() {
    ThirtyOneDaysOfAndroidAITheme {
        HarnessScreen(
            previewState.copy(
                reports = listOf(EngineReport("Device · gemma3-1b-it-int4", Where.DEVICE, 410, emptyList(), prepareError = "OutOfMemoryError")) +
                    previewState.reports.first(),
                stopped = true,
            ),
            {}, {}, {}, {}, {},
        )
    }
}

@Preview(showBackground = true, heightDp = 2400, fontScale = 2f)
@Composable
private fun HarnessScreenLargeFontPreview() {
    ThirtyOneDaysOfAndroidAITheme { HarnessScreen(previewState, {}, {}, {}, {}, {}) }
}

@Preview(showBackground = true, heightDp = 1600, widthDp = 840)
@Composable
private fun HarnessScreenWidePreview() {
    ThirtyOneDaysOfAndroidAITheme { HarnessScreen(previewState, {}, {}, {}, {}, {}) }
}

package com.isem.thirtyonedaysofandroidai.presentation.bench

import android.content.ClipData
import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.isem.thirtyonedaysofandroidai.R
import com.isem.thirtyonedaysofandroidai.domain.Bench
import com.isem.thirtyonedaysofandroidai.domain.BenchRow
import com.isem.thirtyonedaysofandroidai.domain.BenchStep
import com.isem.thirtyonedaysofandroidai.domain.ModelFile
import com.isem.thirtyonedaysofandroidai.domain.PROBES
import com.isem.thirtyonedaysofandroidai.domain.ProbeAnswer
import com.isem.thirtyonedaysofandroidai.presentation.components.AppCard
import com.isem.thirtyonedaysofandroidai.presentation.components.CommandBox
import com.isem.thirtyonedaysofandroidai.presentation.components.PrimaryButton
import com.isem.thirtyonedaysofandroidai.presentation.components.SecondaryButton
import com.isem.thirtyonedaysofandroidai.presentation.theme.ThirtyOneDaysOfAndroidAITheme
import kotlinx.coroutines.launch
import org.koin.androidx.compose.koinViewModel
import java.io.File
import java.util.Locale

@Composable
fun BenchRoot(viewModel: BenchViewModel = koinViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    BenchScreen(
        state = state,
        onToggle = viewModel::toggle,
        onRefresh = viewModel::refresh,
        onRun = viewModel::runBench,
    )
}

/** Day 11: the files to compare, Run bench, then the table and the probes each model failed. */
@Composable
fun BenchScreen(
    state: BenchUiState,
    onToggle: (ModelFile) -> Unit,
    onRefresh: () -> Unit,
    onRun: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            text = stringResource(R.string.bench_title),
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.semantics { heading() },
        )
        Text(
            text = stringResource(R.string.bench_intro),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FilesCard(state = state, onToggle = onToggle, onRefresh = onRefresh)
        PrimaryButton(onClick = onRun, enabled = state.canRun, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.bench_run))
        }
        state.progress?.let { Progress(it) }
        if (state.columns.isNotEmpty()) {
            Results(state)
            Failures(state.columns)
        }
    }
}

@Composable
private fun FilesCard(state: BenchUiState, onToggle: (ModelFile) -> Unit, onRefresh: () -> Unit) {
    AppCard(modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.bench_files), style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.size(4.dp))
        state.files.forEach { file ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .toggleable(
                        value = file.checked,
                        enabled = !state.isRunning,
                        role = Role.Checkbox,
                        onValueChange = { onToggle(file.model) },
                    ),
            ) {
                // The row handles the tap, so the box itself stays out of the accessibility tree.
                Checkbox(checked = file.checked, onCheckedChange = null, enabled = !state.isRunning)
                Spacer(Modifier.width(12.dp))
                Text(
                    text = file.model.name,
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = stringResource(R.string.bench_file_size, file.model.sizeMb),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (state.needsMoreFiles) {
            Spacer(Modifier.size(8.dp))
            Text(
                text = stringResource(R.string.bench_need_two),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.size(8.dp))
            CommandBox("adb push model-b.litertlm ${state.folder}/")
            Spacer(Modifier.size(12.dp))
            SecondaryButton(onClick = onRefresh, enabled = !state.isRunning, minHeight = 48.dp) {
                Text(stringResource(R.string.bench_check_again))
            }
        }
    }
}

@Composable
private fun Progress(progress: BenchProgress) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
        Text(text = progressText(progress), style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun progressText(progress: BenchProgress): String = when (val step = progress.step) {
    BenchStep.Loading -> stringResource(R.string.bench_step_loading, progress.name)
    is BenchStep.Probing -> stringResource(R.string.bench_step_probe, progress.name, step.number, step.of)
    is BenchStep.Speed -> stringResource(R.string.bench_step_speed, progress.name, step.run, step.of)
}

@Composable
private fun tableLines(state: BenchUiState): List<TableLine> {
    val columns = state.columns
    val best = state.best
    val dash = "—"
    val memory = stringResource(R.string.bench_error_memory)
    val load = stringResource(R.string.bench_error_load)
    val failed = stringResource(R.string.bench_error_failed)
    // Resolved once here: string formatting below runs per cell.
    val mbFormat = stringResource(R.string.bench_mb)
    val msFormat = stringResource(R.string.bench_ms)
    val probesFormat = stringResource(R.string.bench_probes)
    fun cell(column: BenchColumn, value: (Bench) -> String) = (column as? BenchColumn.Done)?.bench?.let(value) ?: dash
    return listOf(
        TableLine(
            stringResource(R.string.bench_row_file),
            columns.map { String.format(Locale.getDefault(), mbFormat, it.fileMb) },
            best[BenchRow.FILE].orEmpty(),
        ),
        TableLine(
            stringResource(R.string.bench_row_backend),
            columns.map { column ->
                when (column) {
                    is BenchColumn.Done -> column.bench.backend
                    is BenchColumn.Failed -> when (column.error) {
                        BenchError.OUT_OF_MEMORY -> memory
                        BenchError.LOAD_FAILED -> load
                        BenchError.FAILED -> failed
                    }
                }
            },
        ),
        TableLine(
            stringResource(R.string.bench_row_load),
            columns.map { c -> cell(c) { String.format(Locale.getDefault(), msFormat, it.loadMs) } },
            best[BenchRow.LOAD].orEmpty(),
        ),
        TableLine(
            stringResource(R.string.bench_row_memory),
            columns.map { c -> cell(c) { String.format(Locale.getDefault(), mbFormat, it.ramMb) } },
            best[BenchRow.MEMORY].orEmpty(),
        ),
        TableLine(
            stringResource(R.string.bench_row_probes),
            columns.map { c -> cell(c) { String.format(Locale.getDefault(), probesFormat, it.passed, it.total) } },
            best[BenchRow.PROBES].orEmpty(),
        ),
        TableLine(
            stringResource(R.string.bench_row_speed),
            columns.map { c -> cell(c) { String.format(Locale.getDefault(), "%.1f", it.tokensPerSecond) } },
            best[BenchRow.SPEED].orEmpty(),
        ),
    )
}

@Composable
private fun Results(state: BenchUiState) {
    val lines = tableLines(state)
    val names = state.columns.map { it.name }
    val tradeOff = state.tradeOff?.let {
        stringResource(R.string.bench_trade_off, it.passed, it.total, it.sizePercent)
    }
    val title = stringResource(R.string.bench_title)
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    var copied by remember(state.columns) { mutableStateOf(false) }

    AppCard(modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.bench_results), style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.size(8.dp))
        // Two models fit a phone's width; more scroll sideways at a fixed column width.
        val fixed: Dp? = if (names.size > 2) 104.dp else null
        Column(modifier = if (fixed != null) Modifier.horizontalScroll(rememberScrollState()) else Modifier) {
            TableRow(label = "", count = names.size, fixed = fixed) { i ->
                Text(
                    text = names[i],
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            lines.forEach { line ->
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                TableRow(label = line.label, count = names.size, fixed = fixed) { i -> Cell(text = line.cells[i], best = i in line.best) }
            }
        }
        if (tradeOff != null) {
            Spacer(Modifier.size(12.dp))
            Text(text = tradeOff, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
        }
        Spacer(Modifier.size(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            SecondaryButton(
                onClick = {
                    val text = plainTable(title, names, lines, tradeOff)
                    scope.launch {
                        clipboard.setClipEntry(ClipEntry(ClipData.newPlainText(title, text)))
                        copied = true
                    }
                },
                enabled = !state.isRunning,
                minHeight = 48.dp,
            ) { Text(stringResource(R.string.bench_copy)) }
            if (copied) {
                Text(
                    text = stringResource(R.string.bench_copied),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun TableRow(label: String, count: Int, fixed: Dp?, cell: @Composable (Int) -> Unit) {
    // With a large system font the 112dp label column breaks words, so the label goes above its values.
    val stacked = LocalDensity.current.fontScale >= 1.5f
    val cells: @Composable RowScope.() -> Unit = {
        repeat(count) { i ->
            val width = if (fixed != null) Modifier.width(fixed) else Modifier.weight(1f)
            Column(modifier = width.padding(horizontal = 4.dp, vertical = 6.dp)) { cell(i) }
        }
    }
    if (stacked) {
        Column(modifier = Modifier.padding(top = 6.dp)) {
            if (label.isNotEmpty()) {
                Text(text = label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Row(verticalAlignment = Alignment.CenterVertically) { cells() }
        }
        return
    }
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.heightIn(min = 44.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(112.dp).padding(end = 8.dp),
        )
        cells()
    }
}

/** A value; the row's best one is bold and green on a soft green background. */
@Composable
private fun Cell(text: String, best: Boolean) {
    val bestLabel = stringResource(R.string.bench_best)
    if (best) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f), MaterialTheme.shapes.small)
                .padding(horizontal = 6.dp, vertical = 2.dp)
                .semantics { contentDescription = "$text, $bestLabel" },
        )
    } else {
        Text(text = text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(horizontal = 6.dp))
    }
}

/** Keyword checks are rough, so every failed probe is listed with what the model said. */
@Composable
private fun Failures(columns: List<BenchColumn>) {
    val failed = columns.filterIsInstance<BenchColumn.Done>()
        .map { it.bench.name to it.bench.answers.filterNot(ProbeAnswer::passed) }
        .filter { it.second.isNotEmpty() }
    if (failed.isEmpty()) return
    val noAnswer = stringResource(R.string.bench_no_answer)
    AppCard(modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.bench_failures), style = MaterialTheme.typography.titleMedium)
        failed.forEach { (name, answers) ->
            Spacer(Modifier.size(10.dp))
            Text(name, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            answers.forEach { answer ->
                Spacer(Modifier.size(4.dp))
                Text(
                    text = stringResource(
                        R.string.bench_failure,
                        answer.probe.question,
                        answer.answer.ifBlank { noAnswer }.replace('\n', ' '),
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
}

private fun previewBench(name: String, mb: Long, load: Long, ram: Int, passed: Int, speed: Double) = Bench(
    name = name, fileMb = mb, loadMs = load, ramMb = ram, passed = passed, total = 8,
    tokensPerSecond = speed, backend = "GPU",
    answers = listOf(ProbeAnswer(PROBES[7], "Diordna", passed = passed == 8)),
)

private val previewState = BenchUiState(
    folder = "/storage/emulated/0/Android/data/com.isem.thirtyonedaysofandroidai/files",
    files = listOf(
        BenchFile(ModelFile(File("gemma3-1b-it-int4.litertlm"), 584_417_280)),
        BenchFile(ModelFile(File("gemma-4-E2B-it.litertlm"), 2_588_147_712)),
    ),
    scanned = true,
    columns = listOf(
        BenchColumn.Done(previewBench("gemma3-1b-it-int4", 584, 1_840, 690, 6, 31.4)),
        BenchColumn.Done(previewBench("gemma-4-E2B-it", 2_588, 2_800, 1_420, 8, 14.1)),
    ),
)

@Preview(showBackground = true, heightDp = 1100)
@Composable
private fun BenchScreenPreview() {
    ThirtyOneDaysOfAndroidAITheme { BenchScreen(previewState, {}, {}, {}) }
}

@Preview(showBackground = true, heightDp = 700)
@Composable
private fun BenchScreenRunningPreview() {
    ThirtyOneDaysOfAndroidAITheme {
        BenchScreen(
            previewState.copy(columns = emptyList(), progress = BenchProgress("gemma3-1b-it-int4", BenchStep.Probing(3, 8))),
            {}, {}, {},
        )
    }
}

@Preview(showBackground = true, heightDp = 700, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun BenchScreenOneFileDarkPreview() {
    ThirtyOneDaysOfAndroidAITheme {
        BenchScreen(previewState.copy(files = previewState.files.take(1), columns = emptyList()), {}, {}, {})
    }
}

/** A third model that ran out of memory: its column says so, and three columns scroll sideways. */
@Preview(showBackground = true, heightDp = 1100)
@Composable
private fun BenchScreenThreeModelsOneFailedPreview() {
    ThirtyOneDaysOfAndroidAITheme {
        BenchScreen(
            previewState.copy(
                files = previewState.files + BenchFile(ModelFile(File("gemma-4-E4B-it.litertlm"), 3_654_467_584)),
                columns = previewState.columns + BenchColumn.Failed("gemma-4-E4B-it", 3_654, BenchError.OUT_OF_MEMORY),
            ),
            {}, {}, {},
        )
    }
}

/** Large system font: the label column and the cells must still be readable. */
@Preview(showBackground = true, heightDp = 1600, fontScale = 2f)
@Composable
private fun BenchScreenLargeFontPreview() {
    ThirtyOneDaysOfAndroidAITheme { BenchScreen(previewState, {}, {}, {}) }
}

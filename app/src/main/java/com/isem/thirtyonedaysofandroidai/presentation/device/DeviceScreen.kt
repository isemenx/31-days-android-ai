package com.isem.thirtyonedaysofandroidai.presentation.device

import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.isem.thirtyonedaysofandroidai.R
import com.isem.thirtyonedaysofandroidai.domain.DeviceFacts
import com.isem.thirtyonedaysofandroidai.domain.Fit
import com.isem.thirtyonedaysofandroidai.domain.Fit.FITS
import com.isem.thirtyonedaysofandroidai.domain.Fit.NO_ROOM
import com.isem.thirtyonedaysofandroidai.domain.Fit.TIGHT
import com.isem.thirtyonedaysofandroidai.domain.NanoStatus
import com.isem.thirtyonedaysofandroidai.domain.biggestWith
import com.isem.thirtyonedaysofandroidai.domain.catalogue
import com.isem.thirtyonedaysofandroidai.domain.fitOf
import com.isem.thirtyonedaysofandroidai.presentation.components.AppCard
import com.isem.thirtyonedaysofandroidai.presentation.components.PrimaryButton
import com.isem.thirtyonedaysofandroidai.presentation.share.recordInto
import com.isem.thirtyonedaysofandroidai.presentation.share.shareImage
import com.isem.thirtyonedaysofandroidai.presentation.theme.ThirtyOneDaysOfAndroidAITheme
import kotlinx.coroutines.launch
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun DeviceRoot(
    modifier: Modifier = Modifier,
    viewModel: DeviceViewModel = koinViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    DeviceTheme {
        Surface(modifier = modifier) {
            DeviceScreen(state = state)
        }
    }
}

/**
 * "Can my phone run AI?" (Day 8): the phone's facts, the Gemini Nano badge, which local models fit,
 * and a report card that is shared as a PNG. Stateless apart from the share.
 */
@Composable
fun DeviceScreen(state: DeviceUiState, modifier: Modifier = Modifier) {
    var shareError by remember { mutableStateOf<String?>(null) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val cardLayer = rememberGraphicsLayer()
    val shareTitle = stringResource(R.string.device_share_title)

    Column(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
        ) {
            val facts = state.facts
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.padding(start = 16.dp, top = 16.dp, end = 16.dp),
            ) {
                if (facts == null) {
                    Text(
                        text = stringResource(R.string.device_reading),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    HeaderCard(facts)
                    StatTiles(facts)
                }
                NanoCard(state.nano)
                if (facts != null) {
                    ModelList(state.rows)
                    Text(
                        text = stringResource(R.string.device_rule),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = stringResource(R.string.device_report_card),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(top = 12.dp).semantics { heading() },
                    )
                }
            }
            if (facts != null) {
                // Only the card goes into the shared image, so it paints its own background and
                // keeps its 16dp margin inside the image; that margin lines it up with the cards above.
                ReportCard(
                    facts = facts,
                    state = state,
                    modifier = Modifier
                        .recordInto(cardLayer)
                        .background(MaterialTheme.colorScheme.background)
                        .padding(16.dp),
                )
            }
        }
        shareError?.let {
            Text(
                text = stringResource(R.string.error_prefix, it),
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
        }
        PrimaryButton(
            onClick = {
                scope.launch {
                    shareError = runCatching {
                        shareImage(context, cardLayer, "device", "report.png", shareTitle)
                    }.exceptionOrNull()?.let { it.message ?: it.toString() }
                }
            },
            enabled = state.canShare,
            modifier = Modifier.fillMaxWidth().padding(16.dp),
        ) {
            Text(stringResource(R.string.device_share))
        }
    }
}

/** The phone name, chip and Android version. */
@Composable
private fun HeaderCard(facts: DeviceFacts) {
    AppCard(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = stringResource(R.string.device_title),
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
            color = DeviceTheme.colors.accent,
        )
        Text(
            text = facts.name,
            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
            modifier = Modifier.padding(top = 4.dp).semantics { heading() },
        )
        Text(
            text = stringResource(R.string.device_chip, facts.chip),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 4.dp),
        )
        Text(
            text = stringResource(R.string.device_android, facts.android),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (facts.lowRam) {
            Text(
                text = stringResource(R.string.device_low_ram),
                style = MaterialTheme.typography.bodyMedium,
                color = DeviceTheme.colors.noRoom,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
    }
}

/** Total RAM, free RAM and free storage, in GB with one decimal. */
@Composable
private fun StatTiles(facts: DeviceFacts) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        StatTile(stringResource(R.string.device_total_ram), facts.totalRamGb, Modifier.weight(1f))
        StatTile(stringResource(R.string.device_free_ram), facts.freeRamGb, Modifier.weight(1f))
        StatTile(stringResource(R.string.device_free_storage), facts.freeStorageGb, Modifier.weight(1f))
    }
}

@Composable
private fun StatTile(label: String, gb: Double, modifier: Modifier = Modifier) {
    AppCard(modifier = modifier.semantics(mergeDescendants = true) {}) {
        Text(
            text = stringResource(R.string.device_gb, gb),
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
            color = DeviceTheme.colors.accent,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** The big Gemini Nano badge, or a spinner while AICore is asked. */
@Composable
private fun NanoCard(nano: NanoStatus?) {
    AppCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
        ) {
            if (nano == null) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.size(96.dp)) {
                    CircularProgressIndicator()
                }
            } else {
                NanoBadge(nano, size = 96.dp)
            }
            Text(
                text = stringResource(R.string.nano_title),
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                modifier = Modifier.padding(top = 12.dp),
            )
            Text(
                text = nano?.let { stringResource(it.label()) } ?: stringResource(R.string.nano_checking),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}

/** A circle in the status colour: green ready, amber downloadable or downloading, grey unavailable. */
@Composable
private fun NanoBadge(nano: NanoStatus, size: Dp, modifier: Modifier = Modifier) {
    val (fill, onFill) = nano.colors()
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier.size(size).background(fill, CircleShape),
    ) {
        Text(
            text = stringResource(R.string.nano_word),
            style = MaterialTheme.typography.titleMedium.copy(
                fontWeight = FontWeight.ExtraBold,
                fontSize = (size.value / 4.8f).sp,
            ),
            color = onFill,
        )
    }
}

@Composable
private fun NanoStatus.colors(): Pair<Color, Color> {
    val colors = DeviceTheme.colors
    return when (this) {
        NanoStatus.AVAILABLE -> colors.fits to colors.onStatus
        NanoStatus.DOWNLOADABLE, NanoStatus.DOWNLOADING -> colors.tight to colors.onTight
        NanoStatus.UNAVAILABLE -> colors.unavailable to colors.onStatus
    }
}

private fun NanoStatus.label(): Int = when (this) {
    NanoStatus.AVAILABLE -> R.string.nano_available
    NanoStatus.DOWNLOADABLE -> R.string.nano_downloadable
    NanoStatus.DOWNLOADING -> R.string.nano_downloading
    NanoStatus.UNAVAILABLE -> R.string.nano_unavailable
}

/** The catalogue: name, file size, a Fits / Tight / No room chip and Google's measured speed. */
@Composable
private fun ModelList(rows: List<ModelRow>) {
    AppCard(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = stringResource(R.string.device_models),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.semantics { heading() },
        )
        rows.forEachIndexed { index, row ->
            if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outline)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 10.dp)
                    .semantics(mergeDescendants = true) {},
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Text(
                        text = row.model.name,
                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                    )
                    Text(
                        text = stringResource(R.string.device_file_gb, row.model.fileGb),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(
                        text = stringResource(R.string.device_measured, row.model.measured),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                FitChip(row.fit)
            }
        }
    }
}

/** A round, filled, non-clickable chip: green Fits, amber Tight, red No room. */
@Composable
private fun FitChip(fit: Fit) {
    val colors = DeviceTheme.colors
    val (fill, onFill, text) = when (fit) {
        FITS -> Triple(colors.fits, colors.onStatus, R.string.fit_fits)
        TIGHT -> Triple(colors.tight, colors.onTight, R.string.fit_tight)
        NO_ROOM -> Triple(colors.noRoom, colors.onStatus, R.string.fit_no_room)
    }
    Surface(shape = CircleShape, color = fill, contentColor = onFill) {
        Text(
            text = stringResource(text),
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
        )
    }
}

/** The shareable card: the phone, the Nano badge and the biggest model that fits. */
@Composable
private fun ReportCard(facts: DeviceFacts, state: DeviceUiState, modifier: Modifier = Modifier) {
    val colors = DeviceTheme.colors
    Box(modifier = modifier) {
        AppCard(
            borderColor = colors.accent,
            borderWidth = 2.dp,
            contentPadding = PaddingValues(20.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                text = stringResource(R.string.device_card_brand),
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold, letterSpacing = 2.sp),
                color = colors.accent,
            )
            Text(
                text = facts.name,
                style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.ExtraBold),
                modifier = Modifier.padding(top = 12.dp),
            )
            Text(
                text = stringResource(R.string.device_card_memory, facts.totalRamGb, facts.freeStorageGb),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(top = 20.dp).semantics(mergeDescendants = true) {},
            ) {
                val nano = state.nano
                if (nano == null) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.size(56.dp)) {
                        CircularProgressIndicator(modifier = Modifier.size(32.dp))
                    }
                } else {
                    NanoBadge(nano, size = 56.dp)
                }
                Column(modifier = Modifier.padding(start = 14.dp)) {
                    Text(
                        text = stringResource(R.string.nano_title),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    )
                    Text(
                        text = nano?.let { stringResource(it.label()) } ?: stringResource(R.string.nano_checking),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            HorizontalDivider(
                color = MaterialTheme.colorScheme.outline,
                modifier = Modifier.padding(vertical = 16.dp),
            )
            Column(modifier = Modifier.semantics(mergeDescendants = true) {}) {
                Text(
                    text = stringResource(R.string.device_card_biggest),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                val biggest = state.biggestFit
                if (biggest != null) {
                    Text(
                        text = stringResource(R.string.device_card_model, biggest.name, biggest.fileGb),
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = colors.accent,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                } else {
                    Text(
                        text = stringResource(R.string.device_card_none),
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = colors.noRoom,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                    state.biggestTight?.let {
                        Text(
                            text = stringResource(R.string.device_card_tight, it.name),
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.padding(top = 2.dp),
                        )
                    }
                }
            }
            HorizontalDivider(
                color = MaterialTheme.colorScheme.outline,
                modifier = Modifier.padding(top = 16.dp, bottom = 12.dp),
            )
            Text(
                text = stringResource(R.string.device_card_footer),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

// Previews: an emulator-like phone with no Nano, a Pixel-like phone with Nano, and a low RAM phone
// where nothing fits. The facts are made up for the previews only.
private val emulatorFacts = DeviceFacts("Google sdk_gphone64_arm64", "Unknown", 36, 4.1, 1.6, 9.8, false)
private val pixelFacts = DeviceFacts("Google Pixel 8 Pro", "Google Tensor G3", 36, 12.0, 4.9, 104.3, false)
private val smallFacts = DeviceFacts("Android Go phone", "Unknown", 30, 2.0, 0.6, 12.0, lowRam = true)

private fun previewState(facts: DeviceFacts, nano: NanoStatus?) = DeviceUiState(
    facts = facts,
    nano = nano,
    rows = catalogue.map { ModelRow(it, fitOf(it, facts)) },
    biggestFit = biggestWith(FITS, facts),
    biggestTight = biggestWith(TIGHT, facts),
)

@Preview(name = "Light", showBackground = true, heightDp = 1500)
@Preview(
    name = "Dark",
    showBackground = true,
    heightDp = 1500,
    uiMode = Configuration.UI_MODE_NIGHT_YES or Configuration.UI_MODE_TYPE_NORMAL,
)
private annotation class DevicePreviews

@Composable
private fun DevicePreviewFrame(content: @Composable () -> Unit) {
    ThirtyOneDaysOfAndroidAITheme {
        DeviceTheme {
            Surface(content = content)
        }
    }
}

@DevicePreviews
@Composable
private fun DeviceScreenPixelPreview() {
    DevicePreviewFrame { DeviceScreen(previewState(pixelFacts, NanoStatus.AVAILABLE)) }
}

@DevicePreviews
@Composable
private fun DeviceScreenEmulatorPreview() {
    DevicePreviewFrame { DeviceScreen(previewState(emulatorFacts, NanoStatus.UNAVAILABLE)) }
}

@DevicePreviews
@Composable
private fun DeviceScreenNothingFitsPreview() {
    DevicePreviewFrame { DeviceScreen(previewState(smallFacts, NanoStatus.DOWNLOADABLE)) }
}

@Preview(name = "Checking", showBackground = true, heightDp = 700)
@Composable
private fun DeviceScreenCheckingPreview() {
    DevicePreviewFrame { DeviceScreen(previewState(pixelFacts, null)) }
}

@Preview(name = "Reading", showBackground = true, heightDp = 500)
@Composable
private fun DeviceScreenReadingPreview() {
    DevicePreviewFrame { DeviceScreen(DeviceUiState()) }
}

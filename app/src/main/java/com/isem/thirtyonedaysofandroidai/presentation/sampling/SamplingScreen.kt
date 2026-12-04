package com.isem.thirtyonedaysofandroidai.presentation.sampling

import android.content.res.Configuration
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.isem.thirtyonedaysofandroidai.R
import com.isem.thirtyonedaysofandroidai.presentation.theme.ThirtyOneDaysOfAndroidAITheme
import org.koin.compose.viewmodel.koinViewModel
import kotlin.math.roundToInt
import kotlin.random.Random

@Composable
fun SamplingRoot(
    modifier: Modifier = Modifier,
    viewModel: SamplingViewModel = koinViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    SamplingScreen(
        state = state,
        onTemperatureChange = viewModel::setTemperature,
        onTopKChange = viewModel::setTopK,
        onTopPChange = viewModel::setTopP,
        onPresetClick = viewModel::applyPreset,
        onPickClick = { viewModel.pickWords() },
        modifier = modifier,
    )
}

/** Four cards sized to fit one phone screen; it still scrolls with large system fonts. */
@Composable
fun SamplingScreen(
    state: SamplingUiState,
    onTemperatureChange: (Double) -> Unit,
    onTopKChange: (Int) -> Unit,
    onTopPChange: (Double) -> Unit,
    onPresetClick: (SamplingPreset) -> Unit,
    onPickClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val twoPane = maxWidth >= 600.dp
        val left: @Composable ColumnScope.() -> Unit = {
            SentenceCard(state.lastPick)
            ControlsCard(state, onTemperatureChange, onTopKChange, onTopPChange, onPresetClick)
        }
        val right: @Composable ColumnScope.() -> Unit = {
            DistributionCard(state.bars)
            ResultsCard(state.picks, state.settingsChanged, onPickClick)
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(CardGap),
        ) {
            if (twoPane) {
                Row(horizontalArrangement = Arrangement.spacedBy(CardGap)) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(CardGap), content = left)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(CardGap), content = right)
                }
            } else {
                left()
                right()
            }
        }
    }
}

private val CardGap = 8.dp

/** A rounded surfaceContainer block with a titleMedium heading; [action] sits at the heading's end. */
@Composable
private fun SectionCard(
    title: String,
    modifier: Modifier = Modifier,
    action: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier
                        .weight(1f)
                        .semantics { heading() },
                )
                action?.invoke()
            }
            content()
        }
    }
}

/**
 * The sentence with the drawn word right after "it's". A non-breaking space keeps the word on
 * the same line as the end of the sentence; two fixed lines stop the card from jumping.
 */
@Composable
private fun SentenceCard(lastPick: String?, modifier: Modifier = Modifier) {
    SectionCard(title = stringResource(R.string.sentence_title), modifier = modifier) {
        val accent = MaterialTheme.colorScheme.primary
        Text(
            text = buildAnnotatedString {
                append(stringResource(R.string.sampling_sentence_start))
                append(' ')
                withStyle(
                    SpanStyle(
                        color = accent,
                        fontWeight = FontWeight.SemiBold,
                        textDecoration = if (lastPick != null) TextDecoration.Underline else null,
                    ),
                ) {
                    append(lastPick ?: BLANK)
                }
            },
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Normal),
            minLines = 2,
        )
    }
}

private const val BLANK = "______"

@Composable
private fun ControlsCard(
    state: SamplingUiState,
    onTemperatureChange: (Double) -> Unit,
    onTopKChange: (Int) -> Unit,
    onTopPChange: (Double) -> Unit,
    onPresetClick: (SamplingPreset) -> Unit,
    modifier: Modifier = Modifier,
) {
    SectionCard(title = stringResource(R.string.controls_title), modifier = modifier) {
        // One row when the presets fit; on narrow screens or with a large font they wrap
        // instead of hiding past the edge.
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SamplingPreset.entries.forEach { preset ->
                FilterChip(
                    selected = state.activePreset == preset,
                    onClick = { onPresetClick(preset) },
                    label = { Text(stringResource(preset.labelRes)) },
                )
            }
        }
        // Steps make each slider snap to 0.1 (or to whole numbers for Top-K).
        LabeledSlider(
            label = stringResource(R.string.temperature),
            valueText = stringResource(R.string.one_decimal, state.temperature),
            rangeText = stringResource(R.string.slider_range, "0.1", "2.0"),
            value = state.temperature.toFloat(),
            onValueChange = { onTemperatureChange(it.toDouble()) },
            range = 0.1f..2f,
            steps = 18,
        )
        LabeledSlider(
            label = stringResource(R.string.top_k),
            valueText = state.topK.toString(),
            rangeText = stringResource(R.string.slider_range, "1", "6"),
            value = state.topK.toFloat(),
            onValueChange = { onTopKChange(it.roundToInt()) },
            range = 1f..6f,
            steps = 4,
        )
        LabeledSlider(
            label = stringResource(R.string.top_p),
            valueText = stringResource(R.string.one_decimal, state.topP),
            rangeText = stringResource(R.string.slider_range, "0.1", "1.0"),
            value = state.topP.toFloat(),
            onValueChange = { onTopPChange(it.toDouble()) },
            range = 0.1f..1f,
            steps = 8,
        )
    }
}

private val SamplingPreset.labelRes: Int
    get() = when (this) {
        SamplingPreset.Facts -> R.string.preset_facts
        SamplingPreset.Summary -> R.string.preset_summary
        SamplingPreset.Chat -> R.string.preset_chat
        SamplingPreset.Brainstorm -> R.string.preset_brainstorm
    }

/**
 * One row: name and value on the left, the slider on the right. The limits are not drawn,
 * to save height, but TalkBack reads them with the value.
 */
@Composable
private fun LabeledSlider(
    label: String,
    valueText: String,
    rangeText: String,
    value: Float,
    onValueChange: (Float) -> Unit,
    range: ClosedFloatingPointRange<Float>,
    steps: Int,
    modifier: Modifier = Modifier,
) {
    val labels = @Composable { labelModifier: Modifier ->
        Column(modifier = labelModifier) {
            Text(text = label, style = MaterialTheme.typography.labelLarge)
            Text(
                text = valueText,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
    val slider = @Composable { sliderModifier: Modifier ->
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = range,
            steps = steps,
            modifier = sliderModifier.semantics {
                contentDescription = label
                stateDescription = "$valueText, $rangeText"
            },
        )
    }
    if (isLargeFont()) {
        // The label goes above the slider, so the slider keeps the full width.
        Column(modifier = modifier.fillMaxWidth()) {
            labels(Modifier)
            slider(Modifier.fillMaxWidth())
        }
    } else {
        Row(modifier = modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            labels(Modifier.width(96.dp.scaledLike(MaterialTheme.typography.labelLarge)))
            slider(Modifier.weight(1f))
        }
    }
}

@Composable
private fun DistributionCard(bars: List<WordBar>, modifier: Modifier = Modifier) {
    SectionCard(title = stringResource(R.string.distribution_title), modifier = modifier) {
        Text(
            text = stringResource(R.string.distribution_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            bars.forEach { bar -> WordBarRow(bar) }
        }
    }
}

/**
 * A word, a bar as wide as its chance, and the percentage. Words cut by Top-K / Top-P are
 * greyed out and struck through, so the cut does not rely on color alone.
 */
@Composable
private fun WordBarRow(bar: WordBar, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val textColor = if (bar.kept) colors.onSurface else colors.onSurface.copy(alpha = 0.38f)
    val fillColor = if (bar.kept) colors.primary else colors.onSurface.copy(alpha = 0.24f)
    val fraction by animateFloatAsState(bar.probability.toFloat(), label = "bar")
    val percent = percentText(bar.probability)
    val description = if (bar.kept) {
        stringResource(R.string.bar_description, bar.word, percent)
    } else {
        stringResource(R.string.bar_cut_description, bar.word, percent)
    }

    val word = @Composable { wordModifier: Modifier ->
        Text(
            text = bar.word,
            color = textColor,
            style = MaterialTheme.typography.bodyMedium,
            textDecoration = if (bar.kept) null else TextDecoration.LineThrough,
            modifier = wordModifier,
        )
    }
    val track = @Composable { trackModifier: Modifier ->
        Box(
            modifier = trackModifier
                .height(8.dp)
                .background(colors.surfaceContainerHighest, RoundedCornerShape(4.dp)),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction.coerceIn(0f, 1f))
                    .height(8.dp)
                    .background(fillColor, RoundedCornerShape(4.dp)),
            )
        }
    }
    val percentLabel = @Composable { percentModifier: Modifier ->
        Text(
            text = percent,
            color = textColor,
            style = MaterialTheme.typography.labelMedium,
            textAlign = TextAlign.End,
            modifier = percentModifier,
        )
    }
    val rowModifier = modifier
        .fillMaxWidth()
        .semantics(mergeDescendants = true) { contentDescription = description }

    if (isLargeFont()) {
        // Word and percentage on one line, the bar under them at full width.
        Column(modifier = rowModifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                word(Modifier.weight(1f))
                percentLabel(Modifier)
            }
            track(Modifier.fillMaxWidth())
        }
    } else {
        Row(
            modifier = rowModifier,
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            word(Modifier.width(88.dp.scaledLike(MaterialTheme.typography.bodyMedium)))
            track(Modifier.weight(1f))
            percentLabel(Modifier.width(52.dp.scaledLike(MaterialTheme.typography.labelMedium)))
        }
    }
}

/**
 * From 1.5x font size a label and its slider or bar no longer fit side by side on a phone,
 * so they stack instead.
 */
@Composable
private fun isLargeFont(): Boolean = LocalDensity.current.fontScale >= 1.5f

/**
 * Widens a text column by as much as [style]'s text grows with the system font, so a larger
 * font does not break "Temperature" or "everywhere" in the middle of the word. The factor
 * comes from the style's own size, so it follows Android 14+ non-linear font scaling.
 */
@Composable
private fun Dp.scaledLike(style: TextStyle): Dp {
    val fontSize = style.fontSize
    return this * with(LocalDensity.current) { fontSize.toDp().value / fontSize.value }
}

/** "15.7%", or "<0.1%" for a chance that is not zero but would round to 0.0%. */
@Composable
private fun percentText(probability: Double): String =
    if (probability > 0 && probability < 0.0005) {
        stringResource(R.string.percent_tiny)
    } else {
        stringResource(R.string.percent_value, probability * 100)
    }

/** The "Pick 20 words" button sits in the heading; the counts wrap onto as many lines as they need. */
@Composable
private fun ResultsCard(
    picks: List<Pair<String, Int>>?,
    settingsChanged: Boolean,
    onPickClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    SectionCard(
        title = stringResource(R.string.results_title),
        modifier = modifier,
        action = {
            Button(onClick = onPickClick) { Text(stringResource(R.string.pick_words)) }
        },
    ) {
        // At least one chip row tall, so the empty hint and a single row of chips match.
        Box(
            modifier = Modifier
                .heightIn(min = 36.dp)
                .semantics { liveRegion = LiveRegionMode.Polite },
            contentAlignment = Alignment.CenterStart,
        ) {
            if (picks == null) {
                Text(
                    text = stringResource(
                        if (settingsChanged) R.string.picks_settings_changed else R.string.picks_empty,
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    picks.forEach { (word, count) -> PickChip(word, count) }
                }
            }
        }
    }
}

@Composable
private fun PickChip(word: String, count: Int, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
    ) {
        Text(
            text = buildAnnotatedString {
                append(stringResource(R.string.pick_word_times, word))
                withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(count.toString()) }
            },
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
        )
    }
}

private val previewState = SamplingUiState(
    temperature = 0.8,
    topK = 6,
    topP = 0.9,
    bars = listOf(
        WordBar("flexible", 0.49, kept = true),
        WordBar("open", 0.30, kept = true),
        WordBar("fun", 0.14, kept = true),
        WordBar("everywhere", 0.07, kept = true),
        WordBar("chaotic", 0.02, kept = false),
        WordBar("purple", 0.0001, kept = false),
    ),
    picks = listOf("flexible" to 9, "open" to 7, "fun" to 3, "everywhere" to 1),
    lastPick = "everywhere",
)

@Composable
private fun PreviewScreen(state: SamplingUiState) {
    ThirtyOneDaysOfAndroidAITheme(dynamicColor = false) {
        Surface {
            SamplingScreen(
                state = state,
                onTemperatureChange = {},
                onTopKChange = {},
                onTopPChange = {},
                onPresetClick = {},
                onPickClick = {},
            )
        }
    }
}

@Preview(showBackground = true, heightDp = 800)
@Composable
private fun SamplingScreenPicksPreview() = PreviewScreen(previewState)

@Preview(showBackground = true, heightDp = 800)
@Composable
private fun SamplingScreenSettingsChangedPreview() =
    PreviewScreen(previewState.copy(picks = null, lastPick = null, settingsChanged = true))

@Preview(showBackground = true, heightDp = 800, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun SamplingScreenDarkPreview() = PreviewScreen(previewState)

@Preview(showBackground = true, widthDp = 840, heightDp = 600)
@Composable
private fun SamplingScreenWidePreview() = PreviewScreen(previewState)

/** State with real bars from the ViewModel, so these previews show the same numbers as the app. */
private fun viewModelState(preset: SamplingPreset? = null, pick: Boolean = false): SamplingUiState =
    SamplingViewModel(Random(seed = 3)).run {
        preset?.let(::applyPreset)
        if (pick) pickWords()
        uiState.value
    }

@Preview(showBackground = true, heightDp = 800)
@Composable
private fun SamplingScreenInitialPreview() = PreviewScreen(viewModelState())

@Preview(showBackground = true, heightDp = 800)
@Composable
private fun SamplingScreenFactsPreview() =
    PreviewScreen(viewModelState(SamplingPreset.Facts, pick = true))

@Preview(showBackground = true, widthDp = 360, heightDp = 800)
@Composable
private fun SamplingScreenNarrowPreview() = PreviewScreen(previewState)

@Preview(showBackground = true, heightDp = 800, fontScale = 1.3f)
@Composable
private fun SamplingScreenLargeFontPreview() = PreviewScreen(previewState)

@Preview(showBackground = true, widthDp = 360, heightDp = 1000, fontScale = 2f)
@Composable
private fun SamplingScreenHugeFontNarrowPreview() = PreviewScreen(previewState)

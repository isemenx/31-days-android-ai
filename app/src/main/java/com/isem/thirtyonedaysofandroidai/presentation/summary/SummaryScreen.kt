package com.isem.thirtyonedaysofandroidai.presentation.summary

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.isem.thirtyonedaysofandroidai.R
import com.isem.thirtyonedaysofandroidai.domain.AiError
import com.isem.thirtyonedaysofandroidai.domain.BlockReason
import com.isem.thirtyonedaysofandroidai.domain.CloudReason
import com.isem.thirtyonedaysofandroidai.domain.MAX_ON_DEVICE_TOKENS
import com.isem.thirtyonedaysofandroidai.domain.SummarySource
import com.isem.thirtyonedaysofandroidai.domain.bulletsOf
import com.isem.thirtyonedaysofandroidai.domain.estimateTokens
import com.isem.thirtyonedaysofandroidai.presentation.components.AppCard
import com.isem.thirtyonedaysofandroidai.presentation.components.AppTextField
import com.isem.thirtyonedaysofandroidai.presentation.components.ErrorCard
import com.isem.thirtyonedaysofandroidai.presentation.components.PrimaryButton
import com.isem.thirtyonedaysofandroidai.presentation.components.RetryingText
import com.isem.thirtyonedaysofandroidai.presentation.components.SecondaryButton
import com.isem.thirtyonedaysofandroidai.presentation.components.text
import com.isem.thirtyonedaysofandroidai.presentation.theme.ThirtyOneDaysOfAndroidAITheme
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun SummaryRoot(
    modifier: Modifier = Modifier,
    viewModel: SummaryViewModel = koinViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    SummaryScreen(
        state = state,
        onCloudAllowed = viewModel::setCloudAllowed,
        onSummarise = viewModel::summarise,
        onCancel = viewModel::cancel,
        onRetry = viewModel::retry,
        modifier = modifier,
    )
}

@Composable
fun SummaryScreen(
    state: SummaryUiState,
    onCloudAllowed: (Boolean) -> Unit,
    onSummarise: (String) -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
    onRetry: () -> Unit = {},
) {
    val sample = stringResource(R.string.summary_sample)
    var article by rememberSaveable { mutableStateOf(sample) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        NanoStatus(state.nano)
        CloudSwitch(checked = state.cloudAllowed, onCheckedChange = onCloudAllowed)

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            AppTextField(
                value = article,
                onValueChange = { article = it },
                label = stringResource(R.string.summary_article_label),
                modifier = Modifier.fillMaxWidth(),
                minLines = 6,
                maxLines = 12,
            )
            Counter(article)
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            PrimaryButton(
                onClick = { onSummarise(article) },
                enabled = article.isNotBlank() && !state.running && state.nano != NanoState.Checking,
            ) {
                Text(stringResource(R.string.summary_summarise))
            }
            if (state.running) {
                SecondaryButton(onClick = onCancel) {
                    Text(stringResource(R.string.summary_cancel))
                }
                CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
            }
        }

        state.blocked?.let { BlockedCard(it) }
        RetryingText(state.retrying)
        state.error?.let { error -> ErrorCard(text = error.text(), onRetry = onRetry) }
        if (state.source != null && (state.answer.isNotEmpty() || state.running)) {
            AnswerCard(state)
        }
    }
}

/** "Gemini Nano ready", "Downloading Gemini Nano… 42%" with a bar, or "No Gemini Nano on this phone". */
@Composable
private fun NanoStatus(nano: NanoState) {
    val colors = MaterialTheme.colorScheme
    val (container, content) = when (nano) {
        NanoState.Ready -> colors.primaryContainer to colors.onPrimaryContainer
        is NanoState.Downloading -> colors.secondaryContainer to colors.onSecondaryContainer
        else -> colors.surfaceVariant to colors.onSurfaceVariant
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Surface(shape = CircleShape, color = container, contentColor = content) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .heightIn(min = 36.dp)
                    .padding(horizontal = 14.dp, vertical = 6.dp),
            ) {
                if (nano == NanoState.Checking) {
                    CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp, color = content)
                }
                Text(
                    text = when (nano) {
                        NanoState.Checking -> stringResource(R.string.summary_nano_checking)
                        NanoState.Ready -> stringResource(R.string.summary_nano_ready)
                        is NanoState.Downloading -> stringResource(R.string.summary_nano_downloading, (nano.progress * 100).toInt())
                        NanoState.Unavailable -> stringResource(R.string.summary_nano_unavailable)
                    },
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
        if (nano is NanoState.Downloading) {
            LinearProgressIndicator(progress = { nano.progress }, modifier = Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun CloudSwitch(checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange),
    ) {
        Text(
            text = stringResource(R.string.summary_allow_cloud),
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.weight(1f),
        )
        // The row handles the click, so TalkBack reads the label and the state together.
        Switch(checked = checked, onCheckedChange = null)
    }
}

/** "1,234 characters · ≈ 308 tokens", red with "Will use the cloud" above the on-device limit. */
@Composable
private fun Counter(article: String) {
    val tokens = estimateTokens(article)
    val tooLong = tokens > MAX_ON_DEVICE_TOKENS
    val color = if (tooLong) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = stringResource(R.string.summary_counter, article.length, tokens),
            style = MaterialTheme.typography.labelMedium,
            color = color,
        )
        if (tooLong) {
            Text(
                text = stringResource(R.string.summary_will_use_cloud),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = color,
            )
        }
    }
}

@Composable
private fun BlockedCard(why: BlockReason) {
    AppCard(modifier = Modifier.fillMaxWidth(), borderColor = MaterialTheme.colorScheme.error) {
        Text(text = why.text(), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.error)
    }
}

/** The source label (green on the phone, blue in the cloud), the bullets as they stream, and the timing. */
@Composable
private fun AnswerCard(state: SummaryUiState) {
    val source = state.source ?: return
    val accent = source.color()
    AppCard(modifier = Modifier.fillMaxWidth(), borderColor = accent) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = source.text(),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = accent,
            )
            bulletsOf(state.answer).forEach { bullet ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(text = "•", style = MaterialTheme.typography.bodyLarge, color = accent)
                    Text(text = bullet, style = MaterialTheme.typography.bodyLarge)
                }
            }
            timingText(state)?.let {
                Text(text = it, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun timingText(state: SummaryUiState): String? {
    val first = state.firstWordsMs ?: return if (state.cancelled) stringResource(R.string.cancelled) else null
    return when {
        state.doneMs != null -> stringResource(R.string.summary_timing, first, state.doneMs)
        state.cancelled -> stringResource(R.string.summary_timing_first, first) + " · " + stringResource(R.string.cancelled)
        else -> stringResource(R.string.summary_timing_first, first)
    }
}

@Composable
private fun SummarySource.color(): Color = when (this) {
    SummarySource.OnDevice -> MaterialTheme.colorScheme.primary
    is SummarySource.Cloud -> MaterialTheme.colorScheme.secondary
}

@Composable
private fun SummarySource.text(): String = when (this) {
    SummarySource.OnDevice -> stringResource(R.string.summary_source_device)
    is SummarySource.Cloud -> stringResource(R.string.summary_source_cloud, why.text())
}

@Composable
private fun CloudReason.text(): String = when (this) {
    CloudReason.NoNano -> stringResource(R.string.summary_reason_no_nano)
    CloudReason.TooLong -> stringResource(R.string.summary_reason_too_long)
    CloudReason.NanoBusy -> stringResource(R.string.summary_reason_busy)
    CloudReason.NanoQuota -> stringResource(R.string.summary_reason_quota)
    CloudReason.NanoTooLarge -> stringResource(R.string.summary_reason_too_large)
    is CloudReason.NanoError -> stringResource(R.string.summary_reason_error, code)
}

@Composable
private fun BlockReason.text(): String = when (this) {
    BlockReason.TooShort -> stringResource(R.string.summary_blocked_too_short)
    is BlockReason.CloudOff -> stringResource(R.string.summary_blocked_cloud_off, reason.text())
}

@Composable
private fun SummaryError.text(): String = when (this) {
    is SummaryError.Ai -> error.text()
    is SummaryError.OnDevice -> stringResource(R.string.summary_error_on_device, code)
    SummaryError.Paused -> stringResource(R.string.summary_error_paused)
}

/** The app draws the tab on a Scaffold; a preview needs the same background, in dark too. */
@Composable
private fun SummaryPreviewTheme(dark: Boolean = false, content: @Composable () -> Unit) {
    ThirtyOneDaysOfAndroidAITheme(darkTheme = dark) {
        Surface(content = content)
    }
}

private const val PreviewAnswer = "* Phones now run small language models that work without a network.\n" +
    "* They are private and work offline, but know less and read less text than cloud models.\n" +
    "* Apps try the device first and fall back to the cloud only with the user's consent."

@Preview(name = "On this phone", showBackground = true, heightDp = 1100)
@Composable
private fun SummaryOnDevicePreview() {
    SummaryPreviewTheme {
        SummaryScreen(
            state = SummaryUiState(
                nano = NanoState.Ready,
                source = SummarySource.OnDevice,
                answer = PreviewAnswer,
                firstWordsMs = 412,
                doneMs = 1_870,
            ),
            onCloudAllowed = {}, onSummarise = {}, onCancel = {},
        )
    }
}

@Preview(name = "Cloud, dark", showBackground = true, heightDp = 1100, uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun SummaryCloudPreview() {
    SummaryPreviewTheme(dark = true) {
        SummaryScreen(
            state = SummaryUiState(
                nano = NanoState.Unavailable,
                source = SummarySource.Cloud(CloudReason.NoNano),
                answer = PreviewAnswer,
                firstWordsMs = 1_240,
                doneMs = 2_310,
            ),
            onCloudAllowed = {}, onSummarise = {}, onCancel = {},
        )
    }
}

@Preview(name = "Downloading", showBackground = true)
@Composable
private fun SummaryDownloadingPreview() {
    SummaryPreviewTheme {
        SummaryScreen(
            state = SummaryUiState(nano = NanoState.Downloading(0.42f)),
            onCloudAllowed = {}, onSummarise = {}, onCancel = {},
        )
    }
}

@Preview(name = "Cloud off", showBackground = true, heightDp = 900)
@Composable
private fun SummaryBlockedPreview() {
    SummaryPreviewTheme {
        SummaryScreen(
            state = SummaryUiState(
                nano = NanoState.Unavailable,
                cloudAllowed = false,
                blocked = BlockReason.CloudOff(CloudReason.NoNano),
            ),
            onCloudAllowed = {}, onSummarise = {}, onCancel = {},
        )
    }
}

@Preview(name = "Offline", showBackground = true, heightDp = 900)
@Composable
private fun SummaryOfflinePreview() {
    SummaryPreviewTheme {
        SummaryScreen(
            state = SummaryUiState(
                nano = NanoState.Unavailable,
                source = SummarySource.Cloud(CloudReason.NoNano),
                error = SummaryError.Ai(AiError.OFFLINE),
            ),
            onCloudAllowed = {}, onSummarise = {}, onCancel = {},
        )
    }
}

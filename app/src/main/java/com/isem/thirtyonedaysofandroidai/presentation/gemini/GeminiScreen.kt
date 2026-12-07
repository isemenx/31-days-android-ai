package com.isem.thirtyonedaysofandroidai.presentation.gemini

import com.isem.thirtyonedaysofandroidai.presentation.components.text
import com.isem.thirtyonedaysofandroidai.presentation.components.RetryingText
import com.isem.thirtyonedaysofandroidai.presentation.components.ErrorCard
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.isem.thirtyonedaysofandroidai.R
import com.isem.thirtyonedaysofandroidai.presentation.components.AppTextField
import com.isem.thirtyonedaysofandroidai.presentation.components.PrimaryButton
import com.isem.thirtyonedaysofandroidai.presentation.components.SecondaryButton
import com.isem.thirtyonedaysofandroidai.presentation.theme.ThirtyOneDaysOfAndroidAITheme
import org.koin.compose.viewmodel.koinViewModel
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.DurationUnit

@Composable
fun GeminiRoot(
    modifier: Modifier = Modifier,
    viewModel: GeminiViewModel = koinViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    GeminiScreen(
        state = state,
        onSend = viewModel::send,
        onCancel = viewModel::cancel,
        onRetry = viewModel::retry,
        modifier = modifier,
    )
}

@Composable
fun GeminiScreen(
    state: GeminiUiState,
    onSend: (String) -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
    onRetry: () -> Unit = {},
) {
    val defaultPrompt = stringResource(R.string.prompt_default)
    var prompt by rememberSaveable { mutableStateOf(defaultPrompt) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        AppTextField(
            value = prompt,
            onValueChange = { prompt = it },
            label = stringResource(R.string.prompt_label),
            modifier = Modifier.fillMaxWidth(),
            minLines = 2,
        )

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            PrimaryButton(
                onClick = { onSend(prompt) },
                enabled = prompt.isNotBlank() && !state.isStreaming,
            ) {
                Text(stringResource(R.string.send))
            }
            if (state.isStreaming) {
                SecondaryButton(onClick = onCancel) {
                    Text(stringResource(R.string.stop))
                }
                CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
            }
        }

        RetryingText(state.retrying)
        state.error?.let { error -> ErrorCard(text = error.text(), onRetry = onRetry) }

        if (state.promptTokens != null || state.reply != null) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                state.promptTokens?.let { tokens ->
                    Text(
                        text = stringResource(R.string.reply_tokens, tokens),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                state.reply?.let { reply ->
                    Text(text = reply, style = MaterialTheme.typography.bodyLarge)
                }
                metricsText(state)?.let { metrics ->
                    Text(
                        text = metrics,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

/** "TTFT: 420 ms · Total: 2.8 s" once done, "TTFT: 420 ms" while streaming. */
@Composable
private fun metricsText(state: GeminiUiState): String? {
    val ttftMs = state.ttft?.inWholeMilliseconds
    return when {
        ttftMs != null && state.total != null -> stringResource(
            R.string.metrics_full,
            ttftMs,
            state.total.toDouble(DurationUnit.SECONDS),
        )
        ttftMs != null && !state.cancelled -> stringResource(R.string.metrics_ttft, ttftMs)
        ttftMs != null -> stringResource(R.string.metrics_ttft, ttftMs) +
            " · " + stringResource(R.string.cancelled)
        state.cancelled -> stringResource(R.string.cancelled)
        else -> null
    }
}

@Preview(showBackground = true)
@Composable
private fun GeminiScreenReplyPreview() {
    ThirtyOneDaysOfAndroidAITheme {
        GeminiScreen(
            state = GeminiUiState(
                reply = "A token is a small chunk of text, often a word or part of a word, that a language model reads and writes.",
                promptTokens = 10,
                ttft = 420.milliseconds,
                total = 2.8.seconds,
            ),
            onSend = {},
            onCancel = {},
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun GeminiScreenStreamingPreview() {
    ThirtyOneDaysOfAndroidAITheme {
        GeminiScreen(
            state = GeminiUiState(
                isStreaming = true,
                reply = "A token is a small chunk",
                promptTokens = 10,
                ttft = 420.milliseconds,
            ),
            onSend = {},
            onCancel = {},
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun GeminiScreenCancelledPreview() {
    ThirtyOneDaysOfAndroidAITheme {
        GeminiScreen(
            state = GeminiUiState(
                reply = "A token is a small chunk of text, often",
                promptTokens = 10,
                ttft = 420.milliseconds,
                cancelled = true,
            ),
            onSend = {},
            onCancel = {},
        )
    }
}

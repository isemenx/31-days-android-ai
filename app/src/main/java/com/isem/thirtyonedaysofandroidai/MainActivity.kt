package com.isem.thirtyonedaysofandroidai

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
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
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.isem.thirtyonedaysofandroidai.ui.theme.ThirtyOneDaysOfAndroidAITheme
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.DurationUnit

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            ThirtyOneDaysOfAndroidAITheme {
                AppScreens()
            }
        }
    }
}

/** Tabs: the Gemini chat (Days 1–2), the sampling playground (Day 3) and Roast My Code (Day 4). */
@Composable
fun AppScreens() {
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    // Keeps each tab's saved UI state (typed prompt, scroll) while the other tab is shown.
    val tabStateHolder = rememberSaveableStateHolder()
    Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
        Column(modifier = Modifier.padding(innerPadding)) {
            PrimaryTabRow(selectedTabIndex = selectedTab) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text(stringResource(R.string.tab_gemini)) },
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text(stringResource(R.string.tab_sampling)) },
                )
                Tab(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    text = { Text(stringResource(R.string.tab_roast)) },
                )
            }
            tabStateHolder.SaveableStateProvider(key = selectedTab) {
                when (selectedTab) {
                    0 -> GeminiRoot()
                    1 -> SamplingRoot()
                    else -> RoastRoot()
                }
            }
        }
    }
}

@Composable
fun GeminiRoot(
    modifier: Modifier = Modifier,
    viewModel: GeminiViewModel = viewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    GeminiScreen(
        state = state,
        onSend = viewModel::send,
        onCancel = viewModel::cancel,
        modifier = modifier,
    )
}

@Composable
fun GeminiScreen(
    state: GeminiUiState,
    onSend: (String) -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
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
        OutlinedTextField(
            value = prompt,
            onValueChange = { prompt = it },
            label = { Text(stringResource(R.string.prompt_label)) },
            modifier = Modifier.fillMaxWidth(),
            minLines = 2,
        )

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Button(
                onClick = { onSend(prompt) },
                enabled = prompt.isNotBlank() && !state.isStreaming,
            ) {
                Text(stringResource(R.string.send))
            }
            if (state.isStreaming) {
                OutlinedButton(onClick = onCancel) {
                    Text(stringResource(R.string.stop))
                }
                CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
            }
        }

        state.error?.let { error ->
            Text(
                text = stringResource(R.string.error_prefix, error),
                color = MaterialTheme.colorScheme.error,
            )
        }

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

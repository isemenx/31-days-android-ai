package com.isem.thirtyonedaysofandroidai.presentation.millionaire

import com.isem.thirtyonedaysofandroidai.presentation.components.text
import com.isem.thirtyonedaysofandroidai.presentation.components.RetryingText
import com.isem.thirtyonedaysofandroidai.presentation.components.ErrorCard
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.isem.thirtyonedaysofandroidai.R
import com.isem.thirtyonedaysofandroidai.presentation.components.AppChip
import com.isem.thirtyonedaysofandroidai.presentation.components.AppTextField
import com.isem.thirtyonedaysofandroidai.presentation.components.SecondaryButton

/** Screen 1: pick a chip or type a topic, then start. */
@Composable
fun TopicScreen(
    state: MillionaireUiState,
    onTopicSelect: (String) -> Unit,
    onCustomTopicChange: (String) -> Unit,
    onStart: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxSize().padding(16.dp)) {
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(R.string.millionaire_title),
                style = MaterialTheme.typography.headlineLarge,
                color = MillionaireTheme.colors.prize,
                modifier = Modifier.padding(top = 8.dp).semantics { heading() },
            )
            Text(
                text = stringResource(R.string.millionaire_subtitle),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.padding(top = 16.dp),
            ) {
                topicLabels().forEach { topic ->
                    AppChip(
                        selected = topic == state.selectedTopic,
                        onClick = { onTopicSelect(topic) },
                        label = topic,
                        enabled = !state.isLoading,
                        modifier = Modifier.height(48.dp),
                    )
                }
            }
            AppTextField(
                value = state.customTopic,
                onValueChange = onCustomTopicChange,
                placeholder = stringResource(R.string.millionaire_own_topic),
                enabled = !state.isLoading,
                maxLines = 2,
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            )
            if (state.isLoading) RetryingText(state.retrying, Modifier.padding(top = 8.dp))
            if (state.error != null && !state.isLoading) {
                ErrorCard(
                    text = state.error.text(),
                    onRetry = onRetry,
                    modifier = Modifier
                        .padding(top = 8.dp)
                        .semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        GoldButton(
            onClick = onStart,
            enabled = state.chosenTopic.isNotBlank() && !state.isLoading,
            modifier = Modifier.fillMaxWidth(),
        ) {
            if (state.isLoading) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(stringResource(R.string.millionaire_loading))
                }
            } else {
                Text(stringResource(R.string.millionaire_start))
            }
        }
    }
}

@Composable
internal fun QuizError.text(): String = when (this) {
    QuizError.FailedChecks -> stringResource(R.string.millionaire_failed_checks)
    is QuizError.Ai -> error.text()
    is QuizError.Failure -> stringResource(R.string.error_prefix, message)
}

@LightDarkPreviews
@Composable
private fun TopicScreenPreview() {
    MillionairePreviewFrame {
        TopicScreen(
            state = MillionaireUiState(selectedTopic = "Eurovision"),
            onTopicSelect = {},
            onCustomTopicChange = {},
            onStart = {},
            onRetry = {},
        )
    }
}

@LightDarkPreviews
@Composable
private fun TopicScreenLoadingPreview() {
    MillionairePreviewFrame {
        TopicScreen(
            state = MillionaireUiState(customTopic = "Formula 1", topic = "Formula 1", isLoading = true),
            onTopicSelect = {},
            onCustomTopicChange = {},
            onStart = {},
            onRetry = {},
        )
    }
}

@LightDarkPreviews
@Composable
private fun TopicScreenErrorPreview() {
    MillionairePreviewFrame {
        TopicScreen(
            state = MillionaireUiState(selectedTopic = "Space", topic = "Space", error = QuizError.FailedChecks),
            onTopicSelect = {},
            onCustomTopicChange = {},
            onStart = {},
            onRetry = {},
        )
    }
}

package com.isem.thirtyonedaysofandroidai.presentation.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.isem.thirtyonedaysofandroidai.R
import com.isem.thirtyonedaysofandroidai.domain.AiError
import com.isem.thirtyonedaysofandroidai.presentation.theme.ThirtyOneDaysOfAndroidAITheme

// Day 7: the course's messages for each AiError. A temporary error says "Trying again…" while
// withRetry waits; once the tries run out it says what the user can do instead.

/** The message for a request that failed for good. */
@Composable
fun AiError.text(): String = stringResource(
    when (this) {
        AiError.OFFLINE -> R.string.ai_error_offline
        AiError.QUOTA -> R.string.ai_error_quota
        AiError.SERVER_BUSY -> R.string.ai_error_server_busy
        AiError.TIMEOUT -> R.string.ai_error_timeout
        AiError.BLOCKED -> R.string.ai_error_blocked
        AiError.STOPPED -> R.string.ai_error_stopped
        AiError.NOT_SET_UP -> R.string.ai_error_not_set_up
        AiError.UNKNOWN -> R.string.ai_error_unknown
    },
)

/** The message while withRetry waits for the next try (only temporary errors are retried). */
@Composable
fun AiError.retryingText(): String = stringResource(
    when (this) {
        AiError.OFFLINE -> R.string.ai_retrying_offline
        AiError.QUOTA -> R.string.ai_retrying_quota
        AiError.TIMEOUT -> R.string.ai_retrying_timeout
        else -> R.string.ai_retrying_server_busy
    },
)

/** "The AI is busy. Trying again…": a quiet line while a request waits for its next try. */
@Composable
fun RetryingText(error: AiError?, modifier: Modifier = Modifier) {
    if (error == null) return
    Text(
        text = error.retryingText(),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier,
    )
}

/** A failed request: the message in a card with a Retry button that repeats it. */
@Composable
fun ErrorCard(text: String, onRetry: () -> Unit, modifier: Modifier = Modifier) {
    AppCard(modifier = modifier.fillMaxWidth(), borderColor = MaterialTheme.colorScheme.error) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = text,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.weight(1f),
            )
            SecondaryButton(onClick = onRetry, minHeight = 48.dp) {
                Text(stringResource(R.string.retry))
            }
        }
    }
}

@Preview(name = "Error card")
@Composable
private fun ErrorCardPreview() {
    ThirtyOneDaysOfAndroidAITheme {
        ErrorCard(text = AiError.OFFLINE.text(), onRetry = {})
    }
}

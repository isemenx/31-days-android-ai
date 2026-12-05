package com.isem.thirtyonedaysofandroidai.presentation.interview

import android.content.res.Configuration
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.isem.thirtyonedaysofandroidai.R
import com.isem.thirtyonedaysofandroidai.presentation.theme.ThirtyOneDaysOfAndroidAITheme
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun InterviewRoot(
    modifier: Modifier = Modifier,
    viewModel: InterviewViewModel = koinViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    InterviewScreen(
        state = state,
        onTopicChange = viewModel::setTopic,
        onLevelChange = viewModel::setLevel,
        onStart = viewModel::start,
        onDraftChange = viewModel::setDraft,
        onSend = viewModel::submit,
        onRetry = viewModel::retry,
        onNewInterview = viewModel::newInterview,
        modifier = modifier,
    )
}

/** Mock Interviewer (Day 5): switches between Setup, the chat and the Scorecard. Stateless. */
@Composable
fun InterviewScreen(
    state: InterviewUiState,
    onTopicChange: (Topic) -> Unit,
    onLevelChange: (Level) -> Unit,
    onStart: () -> Unit,
    onDraftChange: (String) -> Unit,
    onSend: () -> Unit,
    onRetry: () -> Unit,
    onNewInterview: () -> Unit,
    modifier: Modifier = Modifier,
) {
    when (state.step) {
        InterviewStep.Setup -> SetupScreen(
            topic = state.topic,
            level = state.level,
            onTopicChange = onTopicChange,
            onLevelChange = onLevelChange,
            onStart = onStart,
            modifier = modifier,
        )
        InterviewStep.Chat -> InterviewChatScreen(
            state = state,
            onDraftChange = onDraftChange,
            onSend = onSend,
            onRetry = onRetry,
            modifier = modifier,
        )
        InterviewStep.Scorecard -> ScorecardScreen(
            state = state,
            onNewInterview = onNewInterview,
            modifier = modifier,
        )
    }
}

internal val Topic.labelRes: Int
    get() = when (this) {
        Topic.COMPOSE -> R.string.topic_compose
        Topic.COROUTINES -> R.string.topic_coroutines
        Topic.ARCHITECTURE -> R.string.topic_architecture
        Topic.PERFORMANCE -> R.string.topic_performance
        Topic.TESTING -> R.string.topic_testing
    }

internal val Level.labelRes: Int
    get() = when (this) {
        Level.JUNIOR -> R.string.level_junior
        Level.MID -> R.string.level_mid
        Level.SENIOR -> R.string.level_senior
    }

/** Every Interview screen is previewed in light and dark. */
@Preview(name = "Light", showBackground = true)
@Preview(name = "Dark", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES or Configuration.UI_MODE_TYPE_NORMAL)
internal annotation class LightDarkPreviews

@Composable
internal fun InterviewPreviewFrame(content: @Composable () -> Unit) {
    ThirtyOneDaysOfAndroidAITheme {
        Surface(content = content)
    }
}

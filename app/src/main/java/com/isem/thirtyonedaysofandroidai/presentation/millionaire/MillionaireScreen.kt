package com.isem.thirtyonedaysofandroidai.presentation.millionaire

import android.content.res.Configuration
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.isem.thirtyonedaysofandroidai.R
import com.isem.thirtyonedaysofandroidai.domain.Question
import com.isem.thirtyonedaysofandroidai.presentation.components.PrimaryButton
import com.isem.thirtyonedaysofandroidai.presentation.theme.ThirtyOneDaysOfAndroidAITheme
import org.koin.compose.viewmodel.koinViewModel
import androidx.compose.foundation.layout.RowScope

@Composable
fun MillionaireRoot(
    modifier: Modifier = Modifier,
    viewModel: QuizViewModel = koinViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    MillionaireTheme {
        Surface(modifier = modifier) {
            MillionaireScreen(
                state = state,
                onTopicSelect = viewModel::selectTopic,
                onCustomTopicChange = viewModel::setCustomTopic,
                onStart = viewModel::start,
                onRetry = viewModel::retry,
                onAnswer = viewModel::answer,
                onNext = viewModel::next,
                onFiftyFifty = viewModel::fiftyFifty,
                onAskAi = viewModel::askAi,
                onReport = viewModel::report,
                onPlayAgain = viewModel::playAgain,
            )
        }
    }
}

/** AI Millionaire (Day 6): switches between Topic, Question and Result. Stateless. */
@Composable
fun MillionaireScreen(
    state: MillionaireUiState,
    onTopicSelect: (String) -> Unit,
    onCustomTopicChange: (String) -> Unit,
    onStart: () -> Unit,
    onRetry: () -> Unit,
    onAnswer: (Int) -> Unit,
    onNext: () -> Unit,
    onFiftyFifty: () -> Unit,
    onAskAi: () -> Unit,
    onReport: () -> Unit,
    onPlayAgain: () -> Unit,
    modifier: Modifier = Modifier,
) {
    when (val step = state.step) {
        MillionaireStep.Topic -> TopicScreen(
            state = state,
            onTopicSelect = onTopicSelect,
            onCustomTopicChange = onCustomTopicChange,
            onStart = onStart,
            onRetry = onRetry,
            modifier = modifier,
        )
        MillionaireStep.Playing -> QuestionScreen(
            state = state,
            onAnswer = onAnswer,
            onNext = onNext,
            onFiftyFifty = onFiftyFifty,
            onAskAi = onAskAi,
            onReport = onReport,
            modifier = modifier,
        )
        is MillionaireStep.Result -> ResultScreen(
            topic = state.topic,
            result = step,
            onPlayAgain = onPlayAgain,
            modifier = modifier,
        )
    }
}

/** A [PrimaryButton] filled with the show's bright gold, in light and dark. */
@Composable
internal fun GoldButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable RowScope.() -> Unit,
) {
    val colors = MillionaireTheme.colors
    MaterialTheme(
        colorScheme = MaterialTheme.colorScheme.copy(primary = colors.gold, onPrimary = colors.onGold),
        typography = MaterialTheme.typography,
    ) {
        PrimaryButton(onClick = onClick, modifier = modifier, enabled = enabled, content = content)
    }
}

/** The text of the topic chips; the chosen label is also what the model gets as the topic. */
@Composable
internal fun topicLabels(): List<String> = listOf(
    stringResource(R.string.millionaire_topic_football),
    stringResource(R.string.millionaire_topic_eurovision),
    stringResource(R.string.millionaire_topic_space),
    stringResource(R.string.millionaire_topic_history),
    stringResource(R.string.millionaire_topic_food),
    stringResource(R.string.millionaire_topic_geography),
)

/** Every AI Millionaire screen is previewed in light and dark. */
@Preview(name = "Light", showBackground = true, heightDp = 780)
@Preview(
    name = "Dark",
    showBackground = true,
    heightDp = 780,
    uiMode = Configuration.UI_MODE_NIGHT_YES or Configuration.UI_MODE_TYPE_NORMAL,
)
internal annotation class LightDarkPreviews

@Composable
internal fun MillionairePreviewFrame(content: @Composable () -> Unit) {
    ThirtyOneDaysOfAndroidAITheme {
        MillionaireTheme {
            Surface(content = content)
        }
    }
}

// Sample questions for the previews only; the game gets its questions from the model.
internal val previewQuestions = listOf(
    Question(
        question = "Which country won the first Eurovision Song Contest in 1956?",
        options = listOf("Italy", "Switzerland", "France", "Netherlands"),
        answer = 1,
        explanation = "Lys Assia won for Switzerland at the first contest, held in Lugano.",
        level = "medium",
    ),
    Question(
        question = "Which club has won the European Cup and Champions League the most times?",
        options = listOf("AC Milan", "Bayern Munich", "Real Madrid", "Liverpool"),
        answer = 2,
        explanation = "Real Madrid has won the competition more often than any other club.",
        level = "easy",
    ),
)

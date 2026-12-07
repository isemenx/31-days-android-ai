package com.isem.thirtyonedaysofandroidai.presentation.millionaire

import com.isem.thirtyonedaysofandroidai.presentation.components.text
import com.isem.thirtyonedaysofandroidai.presentation.components.RetryingText
import com.isem.thirtyonedaysofandroidai.presentation.components.ErrorCard
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.isem.thirtyonedaysofandroidai.R
import com.isem.thirtyonedaysofandroidai.domain.QUESTIONS_PER_GAME
import com.isem.thirtyonedaysofandroidai.presentation.components.AppCard
import com.isem.thirtyonedaysofandroidai.presentation.components.AppCornerShape
import com.isem.thirtyonedaysofandroidai.presentation.components.SecondaryButton
import com.isem.thirtyonedaysofandroidai.presentation.components.TextLinkButton

private val Letters = listOf("A", "B", "C", "D")

/** Screen 2: the prize, the ladder, the question, four options and the lifelines. */
@Composable
fun QuestionScreen(
    state: MillionaireUiState,
    onAnswer: (Int) -> Unit,
    onNext: () -> Unit,
    onFiftyFifty: () -> Unit,
    onAskAi: () -> Unit,
    onReport: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val question = state.current ?: return
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(modifier = Modifier.semantics(mergeDescendants = true) { heading() }) {
            Text(
                text = stringResource(R.string.millionaire_question_for, state.index + 1),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = state.prizeAtStake,
                style = MaterialTheme.typography.headlineMedium,
                color = MillionaireTheme.colors.prize,
            )
        }
        PrizeLadder(
            climbed = state.correctCount,
            current = state.index,
            description = stringResource(R.string.millionaire_ladder_description, state.index + 1, QUESTIONS_PER_GAME),
        )
        AppCard(modifier = Modifier.fillMaxWidth().padding(top = 4.dp), contentPadding = PaddingValues(18.dp)) {
            Text(
                text = question.question,
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.heightIn(min = 72.dp),
            )
        }
        question.options.forEachIndexed { i, option ->
            OptionButton(
                letter = Letters[i],
                text = option,
                state = when {
                    i in state.hidden -> OptionState.Hidden
                    !state.isAnswered -> OptionState.Open
                    i == question.answer -> OptionState.Right
                    i == state.picked -> OptionState.Wrong
                    else -> OptionState.Done
                },
                onClick = { onAnswer(i) },
            )
        }
        if (state.isAnswered) {
            AnswerFeedback(state = state, onNext = onNext)
        } else {
            Lifelines(state = state, onFiftyFifty = onFiftyFifty, onAskAi = onAskAi)
        }
        HintBlock(state = state, onAskAi = onAskAi)
        if (state.isCurrentReported) {
            Text(
                text = stringResource(R.string.millionaire_report_thanks),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .padding(top = 12.dp)
                    .semantics { liveRegion = LiveRegionMode.Polite },
            )
        } else {
            TextLinkButton(onClick = onReport, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                Text(stringResource(R.string.millionaire_report))
            }
        }
    }
}

private enum class OptionState { Open, Hidden, Right, Wrong, Done }

@Composable
private fun OptionButton(letter: String, text: String, state: OptionState, onClick: () -> Unit) {
    val colors = MillionaireTheme.colors
    val scheme = MaterialTheme.colorScheme
    val fill = when (state) {
        OptionState.Right -> colors.correct
        OptionState.Wrong -> colors.wrong
        else -> scheme.surfaceContainerLowest
    }
    val onFill = if (state == OptionState.Right || state == OptionState.Wrong) colors.onAnswer else scheme.onSurface
    val letterColor = if (state == OptionState.Right || state == OptionState.Wrong) colors.onAnswer else colors.prize
    val status = when (state) {
        OptionState.Right -> ", " + stringResource(R.string.millionaire_option_right)
        OptionState.Wrong -> ", " + stringResource(R.string.millionaire_option_wrong)
        else -> ""
    }
    val description = if (state == OptionState.Hidden) {
        stringResource(R.string.millionaire_option_hidden, letter)
    } else {
        stringResource(R.string.millionaire_option_description, letter, text) + status
    }
    Surface(
        onClick = onClick,
        enabled = state == OptionState.Open,
        shape = AppCornerShape,
        color = fill,
        contentColor = onFill,
        border = BorderStroke(1.dp, if (fill == scheme.surfaceContainerLowest) scheme.outline else fill),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .alpha(
                when (state) {
                    OptionState.Hidden -> 0.35f
                    OptionState.Done -> 0.6f
                    else -> 1f
                },
            )
            .clearAndSetSemantics { contentDescription = description },
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
        ) {
            Text(
                text = letter,
                style = MaterialTheme.typography.titleMedium,
                color = letterColor,
                modifier = Modifier.width(30.dp),
            )
            Text(
                text = if (state == OptionState.Hidden) "" else text,
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
            )
        }
    }
}

@Composable
private fun Lifelines(state: MillionaireUiState, onFiftyFifty: () -> Unit, onAskAi: () -> Unit) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
    ) {
        SecondaryButton(
            onClick = onFiftyFifty,
            enabled = !state.fiftyFiftyUsed,
            minHeight = 48.dp,
            modifier = Modifier.weight(1f),
        ) {
            Text(stringResource(R.string.millionaire_fifty_fifty))
        }
        SecondaryButton(
            onClick = onAskAi,
            enabled = !state.askAiUsed && !state.isHintLoading,
            minHeight = 48.dp,
            modifier = Modifier.weight(1f),
        ) {
            Text(
                text = stringResource(if (state.isHintLoading) R.string.millionaire_asking else R.string.millionaire_ask_ai),
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun HintBlock(state: MillionaireUiState, onAskAi: () -> Unit) {
    val hint = state.hint
    val error = state.hintError
    when {
        hint != null -> AppCard(
            modifier = Modifier
                .fillMaxWidth()
                .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
            borderColor = MillionaireTheme.colors.prize,
        ) {
            Text(
                text = stringResource(R.string.millionaire_hint_label),
                style = MaterialTheme.typography.labelLarge,
                color = MillionaireTheme.colors.prize,
            )
            Text(text = hint, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 4.dp))
        }
        state.isHintLoading && state.retrying != null -> RetryingText(state.retrying)
        error is QuizError.Ai -> ErrorCard(
            text = error.error.text(),
            onRetry = onAskAi,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
        error != null -> Text(
            text = stringResource(
                R.string.millionaire_hint_failed,
                (error as? QuizError.Failure)?.message.orEmpty(),
            ),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
    }
}

@Composable
private fun AnswerFeedback(state: MillionaireUiState, onNext: () -> Unit) {
    val colors = MillionaireTheme.colors
    val last = state.index == state.questions.lastIndex
    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.padding(top = 8.dp),
    ) {
        Column(modifier = Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }) {
            Text(
                text = stringResource(if (state.isRight) R.string.millionaire_right else R.string.millionaire_wrong),
                style = MaterialTheme.typography.titleLarge,
                color = if (state.isRight) colors.correct else colors.wrong,
            )
            if (state.isRight) {
                Text(
                    text = state.current?.explanation.orEmpty(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        GoldButton(onClick = onNext, modifier = Modifier.fillMaxWidth()) {
            Text(
                stringResource(
                    if (state.isRight && !last) R.string.millionaire_next else R.string.millionaire_see_result,
                ),
            )
        }
    }
}

@LightDarkPreviews
@Composable
private fun QuestionScreenPreview() {
    MillionairePreviewFrame {
        QuestionScreen(
            state = MillionaireUiState(
                step = MillionaireStep.Playing,
                topic = "Eurovision",
                questions = List(QUESTIONS_PER_GAME) { previewQuestions[0] },
                index = 6,
                hidden = setOf(2, 3),
                fiftyFiftyUsed = true,
                askAiUsed = true,
                hint = "Think of the country that hosted the very first contest.",
            ),
            onAnswer = {},
            onNext = {},
            onFiftyFifty = {},
            onAskAi = {},
            onReport = {},
        )
    }
}

@LightDarkPreviews
@Composable
private fun QuestionScreenAnsweredPreview() {
    MillionairePreviewFrame {
        QuestionScreen(
            state = MillionaireUiState(
                step = MillionaireStep.Playing,
                topic = "Football",
                questions = List(QUESTIONS_PER_GAME) { previewQuestions[1] },
                index = 3,
                picked = 0,
            ),
            onAnswer = {},
            onNext = {},
            onFiftyFifty = {},
            onAskAi = {},
            onReport = {},
        )
    }
}

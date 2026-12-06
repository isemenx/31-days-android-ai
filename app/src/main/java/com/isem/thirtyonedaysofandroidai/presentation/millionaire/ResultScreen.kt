package com.isem.thirtyonedaysofandroidai.presentation.millionaire

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.isem.thirtyonedaysofandroidai.R
import com.isem.thirtyonedaysofandroidai.domain.QUESTIONS_PER_GAME
import com.isem.thirtyonedaysofandroidai.domain.Question
import com.isem.thirtyonedaysofandroidai.presentation.components.AppCard
import com.isem.thirtyonedaysofandroidai.presentation.components.AppCornerShape
import com.isem.thirtyonedaysofandroidai.presentation.components.SecondaryButton
import com.isem.thirtyonedaysofandroidai.presentation.share.recordInto
import com.isem.thirtyonedaysofandroidai.presentation.share.shareImage
import kotlinx.coroutines.launch

/**
 * Screen 3: the prize card (shared as a PNG, with the course's text as the caption) and the
 * question the player missed if they lost.
 */
@Composable
fun ResultScreen(
    topic: String,
    result: MillionaireStep.Result,
    onPlayAgain: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var shareError by remember { mutableStateOf<String?>(null) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val cardLayer = rememberGraphicsLayer()
    val shareTitle = stringResource(R.string.millionaire_share_title)
    val shareText = stringResource(R.string.millionaire_share_text, result.prize, topic)

    Column(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
        ) {
            // Only the card goes into the shared image, so it paints its own background and keeps
            // its 16dp margin inside the image.
            PrizeCard(
                topic = topic,
                result = result,
                modifier = Modifier
                    .recordInto(cardLayer)
                    .background(MaterialTheme.colorScheme.background)
                    .padding(16.dp),
            )
            result.missed?.let { missed ->
                MissedCard(missed = missed, modifier = Modifier.padding(horizontal = 16.dp))
            }
        }
        shareError?.let {
            Text(
                text = stringResource(R.string.error_prefix, it),
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth().padding(16.dp),
        ) {
            GoldButton(
                onClick = {
                    scope.launch {
                        shareError = runCatching {
                            shareImage(context, cardLayer, "millionaire", "prize.png", shareTitle, shareText)
                        }.exceptionOrNull()?.let { it.message ?: it.toString() }
                    }
                },
                modifier = Modifier.weight(1f),
            ) {
                Text(stringResource(R.string.millionaire_share))
            }
            SecondaryButton(onClick = onPlayAgain, modifier = Modifier.weight(1f)) {
                Text(stringResource(R.string.millionaire_play_again))
            }
        }
    }
}

/** The shareable card: the show's name, the prize, the ladder climbed, the topic and a challenge. */
@Composable
private fun PrizeCard(topic: String, result: MillionaireStep.Result, modifier: Modifier = Modifier) {
    val colors = MillionaireTheme.colors
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = AppCornerShape,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(2.dp, colors.prize),
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Text(
                text = stringResource(R.string.millionaire_card_brand),
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold, letterSpacing = 2.sp),
                color = colors.prize,
            )
            Column(modifier = Modifier.padding(top = 20.dp).semantics(mergeDescendants = true) { heading() }) {
                Text(
                    text = stringResource(R.string.millionaire_you_won),
                    style = MaterialTheme.typography.titleLarge,
                )
                Text(
                    text = result.prize,
                    style = MaterialTheme.typography.displaySmall.copy(fontSize = 44.sp, fontWeight = FontWeight.ExtraBold),
                    color = colors.prize,
                )
            }
            PrizeLadder(
                climbed = result.correct,
                // The step the player missed shows in red.
                current = if (result.missed != null) result.correct else null,
                currentColor = colors.wrong,
                description = stringResource(R.string.millionaire_card_ladder, result.correct, QUESTIONS_PER_GAME),
                modifier = Modifier.padding(top = 16.dp),
            )
            Text(
                text = stringResource(R.string.millionaire_topic_line, topic),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 20.dp),
            )
            Text(
                text = stringResource(
                    if (result.missed == null) R.string.millionaire_won_it_all else R.string.millionaire_card_beat_me,
                ),
                style = MaterialTheme.typography.titleLarge,
                color = if (result.missed == null) colors.correct else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(top = 4.dp),
            )
            HorizontalDivider(
                color = MaterialTheme.colorScheme.outline,
                modifier = Modifier.padding(top = 20.dp, bottom = 12.dp),
            )
            Text(
                text = stringResource(R.string.millionaire_card_footer),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** The question the player missed, the right answer and why. Not part of the shared image. */
@Composable
private fun MissedCard(missed: Question, modifier: Modifier = Modifier) {
    val colors = MillionaireTheme.colors
    AppCard(modifier = modifier.fillMaxWidth()) {
        Text(
            text = stringResource(R.string.millionaire_missed),
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
            color = colors.wrong,
        )
        Text(
            text = missed.question,
            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
            modifier = Modifier.padding(top = 6.dp),
        )
        Text(
            text = stringResource(R.string.millionaire_right_answer),
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
            color = colors.correct,
            modifier = Modifier.padding(top = 20.dp),
        )
        Text(
            text = missed.options[missed.answer],
            style = MaterialTheme.typography.titleMedium.copy(fontSize = 17.sp),
            modifier = Modifier.padding(top = 4.dp),
        )
        Text(
            text = missed.explanation,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 12.dp),
        )
    }
}

@LightDarkPreviews
@Composable
private fun ResultScreenLostPreview() {
    MillionairePreviewFrame {
        ResultScreen(
            topic = "Eurovision",
            result = MillionaireStep.Result(correct = 7, missed = previewQuestions[0]),
            onPlayAgain = {},
        )
    }
}

@LightDarkPreviews
@Composable
private fun ResultScreenWonPreview() {
    MillionairePreviewFrame {
        ResultScreen(
            topic = "Football",
            result = MillionaireStep.Result(correct = 10, missed = null),
            onPlayAgain = {},
        )
    }
}

package com.isem.thirtyonedaysofandroidai.presentation.interview

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.isem.thirtyonedaysofandroidai.R
import com.isem.thirtyonedaysofandroidai.presentation.components.AppCard
import com.isem.thirtyonedaysofandroidai.presentation.components.PrimaryButton
import com.isem.thirtyonedaysofandroidai.presentation.components.SecondaryButton
import com.isem.thirtyonedaysofandroidai.domain.Scorecard
import com.isem.thirtyonedaysofandroidai.domain.Usage
import com.isem.thirtyonedaysofandroidai.presentation.share.recordInto
import com.isem.thirtyonedaysofandroidai.presentation.share.shareImage
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
fun ScorecardScreen(
    state: InterviewUiState,
    onNewInterview: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var shareError by remember { mutableStateOf<String?>(null) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val cardLayer = rememberGraphicsLayer()
    val shareTitle = stringResource(R.string.interview_share_title)

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Only this part goes into the shared image, so it paints its own background and keeps
        // its 16dp margin inside the image; the screen itself adds no padding around it.
        Scorecard(
            state = state,
            modifier = Modifier
                .recordInto(cardLayer)
                .background(MaterialTheme.colorScheme.background)
                .padding(16.dp),
        )
        shareError?.let {
            Text(
                text = stringResource(R.string.error_prefix, it),
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(horizontal = 16.dp),
        ) {
            PrimaryButton(
                onClick = {
                    scope.launch {
                        shareError = runCatching {
                            shareImage(context, cardLayer, "interviews", "scorecard.png", shareTitle)
                        }.exceptionOrNull()?.let { it.message ?: it.toString() }
                    }
                },
                modifier = Modifier.weight(1f),
            ) {
                Text(stringResource(R.string.roast_share))
            }
            SecondaryButton(onClick = onNewInterview, modifier = Modifier.weight(1f)) {
                Text(stringResource(R.string.new_interview), maxLines = 1)
            }
        }
    }
}

/** The shareable scorecard: the big score, three cards, the memory comparison and a footer. */
@Composable
private fun Scorecard(state: InterviewUiState, modifier: Modifier = Modifier) {
    val full = state.full
    val scorecard = full?.scorecard
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            text = stringResource(
                R.string.scorecard_title,
                stringResource(state.topic.labelRes),
                stringResource(state.level.labelRes),
            ),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (scorecard != null) {
            CountingScore(score = scorecard.score)
            InfoCard(
                title = stringResource(R.string.strongest_answer),
                body = scorecard.strongest,
                accent = MaterialTheme.colorScheme.primary,
            )
            InfoCard(
                title = stringResource(R.string.weakest_answer),
                body = scorecard.weakest,
                accent = MaterialTheme.colorScheme.error,
            )
            InfoCard(
                title = stringResource(R.string.study_next),
                body = scorecard.studyNext,
                accent = MaterialTheme.colorScheme.secondary,
            )
        } else if (full != null) {
            // The model ignored the format: show what it said instead.
            Text(
                text = stringResource(R.string.scorecard_plain_reply),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            AppCard(modifier = Modifier.fillMaxWidth()) {
                Text(full.reply, style = MaterialTheme.typography.bodyLarge)
            }
        }
        MemoryComparison(state)
        Text(
            text = stringResource(R.string.interview_footer),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** A huge "7/10" whose number counts up from 0. */
@Composable
private fun CountingScore(score: Int) {
    // Previews render a single frame, so they show the final number.
    val start = if (LocalInspectionMode.current) score.toFloat() else 0f
    val shown = remember(score) { Animatable(start) }
    LaunchedEffect(score) {
        shown.animateTo(score.toFloat(), tween(durationMillis = 600 + score * 80, easing = FastOutSlowInEasing))
    }
    val description = stringResource(R.string.score_description, score)
    Row(
        verticalAlignment = Alignment.Bottom,
        modifier = Modifier.semantics(mergeDescendants = true) { contentDescription = description },
    ) {
        Text(
            text = shown.value.roundToInt().toString(),
            style = TextStyle(fontSize = 88.sp, lineHeight = 92.sp, fontWeight = FontWeight.ExtraBold),
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.alignByBaseline(),
        )
        Text(
            text = stringResource(R.string.roast_out_of_ten),
            style = TextStyle(fontSize = 34.sp, fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .alignByBaseline()
                .padding(start = 4.dp),
        )
    }
}

/** A white card with a coloured bar on the left, a coloured title and the text. */
@Composable
private fun InfoCard(title: String, body: String, accent: Color) {
    AppCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.height(IntrinsicSize.Min),
        ) {
            Box(
                modifier = Modifier
                    .width(5.dp)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(2.dp))
                    .background(accent),
            )
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(text = title, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = accent)
                Text(text = body, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

/** "Full memory" vs "Last 3 turns": the same last answer, scored with different history. */
@Composable
private fun MemoryComparison(state: InterviewUiState) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(text = stringResource(R.string.compare_title), style = MaterialTheme.typography.titleMedium)
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.height(IntrinsicSize.Min),
        ) {
            MemoryColumn(
                title = stringResource(R.string.memory_full),
                report = state.full,
                accent = MaterialTheme.colorScheme.primary,
                modifier = Modifier.weight(1f),
            )
            MemoryColumn(
                title = stringResource(R.string.memory_last_3),
                report = state.short,
                accent = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun MemoryColumn(title: String, report: FinalReport?, accent: Color, modifier: Modifier = Modifier) {
    AppCard(borderColor = accent, borderWidth = 2.dp, modifier = modifier.fillMaxHeight()) {
        Text(text = title, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = accent)
        val score = report?.scorecard?.score
        Text(
            text = if (score != null) {
                stringResource(R.string.score_out_of_ten, score)
            } else {
                stringResource(R.string.score_missing)
            },
            style = MaterialTheme.typography.headlineMedium,
            modifier = Modifier.padding(vertical = 4.dp),
        )
        report?.let {
            Text(
                text = stringResource(R.string.input_tokens, it.usage.input),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@LightDarkPreviews
@Composable
private fun ScorecardScreenPreview() {
    InterviewPreviewFrame {
        ScorecardScreen(state = previewScorecard, onNewInterview = {})
    }
}

@LightDarkPreviews
@Composable
private fun ScorecardScreenPlainReplyPreview() {
    InterviewPreviewFrame {
        ScorecardScreen(state = previewPlainScorecard, onNewInterview = {})
    }
}

private val previewFull = Scorecard(
    score = 7,
    strongest = "Answer 2: clear split between rememberSaveable and the ViewModel.",
    weakest = "Answer 4: named derivedStateOf but not when it actually helps.",
    studyNext = "Stability and skipping in recomposition",
)

private val previewScorecard = InterviewUiState(
    step = InterviewStep.Scorecard,
    topic = Topic.COMPOSE,
    level = Level.MID,
    answered = 5,
    full = FinalReport("Score: 7/10", previewFull, Usage(612, 75)),
    short = FinalReport(
        "Score: 6/10",
        previewFull.copy(score = 6, weakest = "Answers 1 and 2 are missing, so I can't judge them."),
        Usage(298, 69),
    ),
)

private val previewPlainScorecard = previewScorecard.copy(
    full = FinalReport(
        "Thanks for your time! Overall a solid interview with good instincts on state.",
        scorecard = null,
        usage = Usage(612, 40),
    ),
)

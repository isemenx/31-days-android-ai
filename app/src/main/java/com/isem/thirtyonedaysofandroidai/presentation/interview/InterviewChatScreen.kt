package com.isem.thirtyonedaysofandroidai.presentation.interview

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.isem.thirtyonedaysofandroidai.R
import com.isem.thirtyonedaysofandroidai.presentation.components.AppCard
import com.isem.thirtyonedaysofandroidai.presentation.components.AppCornerShape
import com.isem.thirtyonedaysofandroidai.presentation.components.AppTextField
import com.isem.thirtyonedaysofandroidai.presentation.components.SecondaryButton
import com.isem.thirtyonedaysofandroidai.presentation.components.SendIconButton
import com.isem.thirtyonedaysofandroidai.domain.INTERVIEW_QUESTIONS
import com.isem.thirtyonedaysofandroidai.domain.Usage

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun InterviewChatScreen(
    state: InterviewUiState,
    onDraftChange: (String) -> Unit,
    onSend: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val imeVisible = WindowInsets.isImeVisible
    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            // Keeps the answer box and Send above the keyboard.
            .imePadding()
            .padding(horizontal = 16.dp, vertical = if (imeVisible) 8.dp else 16.dp),
    ) {
        // A short, wide window (a phone in landscape): the chat gets its own column, so it isn't
        // squeezed into the few lines left under the header and the answer box.
        if (maxWidth > maxHeight && maxHeight < 480.dp) {
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Column(
                    modifier = Modifier
                        .weight(0.42f)
                        .fillMaxHeight()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (imeVisible) {
                        // With the keyboard open only a sliver of height is left: keep a one-line
                        // title and the answer box, and give the rest to the chat.
                        Text(
                            text = stringResource(R.string.question_progress, state.questionNumber, INTERVIEW_QUESTIONS),
                            style = MaterialTheme.typography.titleMedium,
                        )
                    } else {
                        QuestionProgress(question = state.questionNumber)
                        TokenMeter(requests = state.requests, totalTokens = state.totalTokens, totalUsd = state.totalUsd)
                    }
                    ErrorRow(state.error, onRetry)
                    AnswerRow(state, onDraftChange, onSend, maxLines = if (imeVisible) 2 else 3)
                }
                Messages(
                    messages = state.messages,
                    isWaiting = state.isWaiting,
                    modifier = Modifier
                        .weight(0.58f)
                        .fillMaxHeight(),
                )
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                QuestionProgress(question = state.questionNumber)
                TokenMeter(requests = state.requests, totalTokens = state.totalTokens, totalUsd = state.totalUsd)
                Messages(
                    messages = state.messages,
                    isWaiting = state.isWaiting,
                    modifier = Modifier.weight(1f),
                )
                ErrorRow(state.error, onRetry)
                AnswerRow(state, onDraftChange, onSend, maxLines = 5)
            }
        }
    }
}

@Composable
private fun ErrorRow(error: InterviewError?, onRetry: () -> Unit) {
    if (error == null) return
    val text = when (error) {
        is InterviewError.Failure -> stringResource(R.string.error_prefix, error.message)
        InterviewError.EmptyReply -> stringResource(R.string.interview_empty_reply)
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = text,
            color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f),
        )
        SecondaryButton(onClick = onRetry, minHeight = 48.dp) {
            Text(stringResource(R.string.retry))
        }
    }
}

/** The answer box and the round Send button. */
@Composable
private fun AnswerRow(
    state: InterviewUiState,
    onDraftChange: (String) -> Unit,
    onSend: () -> Unit,
    maxLines: Int,
) {
    Row(
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        AppTextField(
            value = state.draft,
            onValueChange = onDraftChange,
            placeholder = stringResource(R.string.answer_placeholder),
            enabled = !state.isWaiting,
            minLines = 2,
            maxLines = maxLines,
            modifier = Modifier.weight(1f),
        )
        SendIconButton(
            onClick = onSend,
            contentDescription = stringResource(R.string.send),
            enabled = state.canSend,
        )
    }
}

/** "Question 3 of 5" and a progress bar of 5 steps. */
@Composable
private fun QuestionProgress(question: Int) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = stringResource(R.string.question_progress, question, INTERVIEW_QUESTIONS),
            style = MaterialTheme.typography.titleLarge,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            repeat(INTERVIEW_QUESTIONS) { step ->
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(7.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(
                            if (step < question) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.outlineVariant
                            },
                        ),
                )
            }
        }
    }
}

/** A slim card: "1,240 tokens · $0.0009" and one small bar per request, sized by its input tokens. */
@Composable
private fun TokenMeter(requests: List<Usage>, totalTokens: Int, totalUsd: Double) {
    val description = pluralStringResource(R.plurals.meter_description, requests.size, requests.size)
    AppCard(
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = stringResource(R.string.meter_summary, totalTokens, totalUsd),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.weight(1f),
            )
            // At least MeterScaleTokens, so the first ~200-token bars start short and keep their height
            // until a request grows past the scale.
            val scale = maxOf(requests.maxOfOrNull { it.input } ?: 0, MeterScaleTokens)
            // The bars sit left-aligned in a fixed-width slot, so old bars stay put and each new
            // bar appears on the right (a wrap-content row would shift left as it grows). TalkBack
            // reads the summary text, then "N requests so far" for the bars.
            Row(
                horizontalArrangement = Arrangement.spacedBy(MeterBarGap),
                verticalAlignment = Alignment.Bottom,
                modifier = Modifier
                    .height(28.dp)
                    // A minimum, not a fixed width: extra bars (a retried final pair) still show.
                    .widthIn(min = MeterBarWidth * MeterMaxBars + MeterBarGap * (MeterMaxBars - 1))
                    .semantics { contentDescription = description },
            ) {
                requests.forEach { usage ->
                    MeterBar(fraction = usage.input.toFloat() / scale)
                }
            }
        }
    }
}

private val MeterBarWidth = 9.dp
private val MeterBarGap = 4.dp

/**
 * Bars the slot is sized for: one request to start and one per answer 1–4. The full-memory
 * request for answer 5 shows while the last-3 one runs (and again on each Retry if that one
 * fails); those extra bars widen the row.
 */
private const val MeterMaxBars = INTERVIEW_QUESTIONS

/** About the input of the last chat request with full memory; larger requests rescale the bars. */
private const val MeterScaleTokens = 500

/**
 * A bar that grows to [fraction] of the meter's height when it first appears. Bars are sized
 * against the largest request, so a bigger new request makes the old bars shorter: they jump to
 * their new height at once, so only the new bar is ever animating.
 */
@Composable
private fun MeterBar(fraction: Float) {
    val target = fraction.coerceIn(0.15f, 1f)
    val start = if (LocalInspectionMode.current) target else 0f
    val height = remember { Animatable(start) }
    var grown by remember { mutableStateOf(start == target) }
    LaunchedEffect(target) {
        if (grown) {
            height.snapTo(target)
        } else {
            height.animateTo(target, tween(500, easing = FastOutSlowInEasing))
            grown = true
        }
    }
    Box(
        modifier = Modifier
            .width(MeterBarWidth)
            .fillMaxHeight(height.value.coerceIn(0.01f, 1f))
            .clip(RoundedCornerShape(2.dp))
            .background(MaterialTheme.colorScheme.secondary),
    )
}

@Composable
private fun Messages(messages: List<ChatMessage>, isWaiting: Boolean, modifier: Modifier = Modifier) {
    val listState = rememberLazyListState()
    val count = messages.size + if (isWaiting) 1 else 0
    // Follows the newest message. Keyed on both values: a reply replaces the typing dots, so the
    // item count alone stays the same. The top of the newest item goes to the top of the list,
    // or the list stops at its end when the item is shorter than the screen.
    LaunchedEffect(messages.size, isWaiting) {
        if (count > 0) listState.animateScrollToItem(count - 1)
    }
    LazyColumn(
        state = listState,
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier.fillMaxWidth(),
    ) {
        itemsIndexed(messages) { _, message ->
            if (message.fromInterviewer) InterviewerBubble(message.text) else AnswerBubble(message.text)
        }
        if (isWaiting) {
            item { TypingDots() }
        }
    }
}

/** Interviewer messages: left, in white outlined cards. */
@Composable
private fun InterviewerBubble(text: String) {
    Row(modifier = Modifier.fillMaxWidth()) {
        AppCard(modifier = Modifier.weight(1f, fill = false)) {
            Text(text = text, style = MaterialTheme.typography.bodyLarge)
        }
        Spacer(Modifier.width(BubbleInset))
    }
}

/** My answers: right, in filled green cards. */
@Composable
private fun AnswerBubble(text: String) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
        Spacer(Modifier.width(BubbleInset))
        Surface(
            shape = AppCornerShape,
            color = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier.weight(1f, fill = false),
        ) {
            Text(text = text, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(16.dp))
        }
    }
}

/** Keeps every bubble at most ~85% of the width, so the two sides stay apart. */
private val BubbleInset = 48.dp

/** Three dots that pulse one after another while the interviewer is "typing". */
@Composable
private fun TypingDots() {
    val description = stringResource(R.string.waiting_description)
    val transition = rememberInfiniteTransition(label = "typing")
    Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
            .padding(start = 14.dp, top = 8.dp, bottom = 8.dp)
            .semantics { contentDescription = description },
    ) {
        repeat(3) { index ->
            val alpha by transition.animateFloat(
                initialValue = 0.3f,
                targetValue = 0.9f,
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = 450, delayMillis = index * 150),
                    repeatMode = RepeatMode.Reverse,
                ),
                label = "dot$index",
            )
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .alpha(alpha)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.onSurfaceVariant),
            )
        }
    }
}

@LightDarkPreviews
@Composable
private fun InterviewChatScreenPreview() {
    InterviewPreviewFrame {
        InterviewChatScreen(state = previewChat, onDraftChange = {}, onSend = {}, onRetry = {})
    }
}

@Preview(name = "Landscape", showBackground = true, widthDp = 800, heightDp = 360)
@Composable
private fun InterviewChatScreenLandscapePreview() {
    InterviewPreviewFrame {
        InterviewChatScreen(state = previewWaiting, onDraftChange = {}, onSend = {}, onRetry = {})
    }
}

@LightDarkPreviews
@Composable
private fun InterviewChatScreenWaitingPreview() {
    InterviewPreviewFrame {
        InterviewChatScreen(state = previewWaiting, onDraftChange = {}, onSend = {}, onRetry = {})
    }
}

@LightDarkPreviews
@Composable
private fun InterviewChatScreenErrorPreview() {
    InterviewPreviewFrame {
        InterviewChatScreen(state = previewFailed, onDraftChange = {}, onSend = {}, onRetry = {})
    }
}

private val previewChat = InterviewUiState(
    step = InterviewStep.Chat,
    messages = listOf(
        ChatMessage(true, "What does remember do in Compose, and when is its value lost?"),
        ChatMessage(false, "It keeps a value across recompositions. It's lost when the composable leaves the composition."),
        ChatMessage(true, "Good. And across a configuration change, like a rotation? What would you use then?"),
        ChatMessage(false, "rememberSaveable, or a ViewModel for screen state."),
        ChatMessage(true, "Your screen shows a list from a Flow. How do you collect it so it stops in the background?"),
    ),
    answered = 2,
    draft = "collectAsStateWithLifecycle",
    requests = listOf(Usage(180, 40), Usage(260, 52), Usage(345, 61)),
)

private val previewWaiting = previewChat.copy(
    messages = previewChat.messages + ChatMessage(false, "collectAsStateWithLifecycle, it stops below STARTED."),
    draft = "",
    isWaiting = true,
)

private val previewFailed = previewChat.copy(error = InterviewError.Failure("Something unexpected happened."))

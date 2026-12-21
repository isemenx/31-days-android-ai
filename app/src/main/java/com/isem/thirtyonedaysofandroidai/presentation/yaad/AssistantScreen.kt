package com.isem.thirtyonedaysofandroidai.presentation.yaad

import android.content.res.Configuration
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.isem.thirtyonedaysofandroidai.R
import com.isem.thirtyonedaysofandroidai.domain.AiError
import com.isem.thirtyonedaysofandroidai.domain.CREATE_TASK
import com.isem.thirtyonedaysofandroidai.domain.LIST_TASKS
import com.isem.thirtyonedaysofandroidai.domain.MAKE_PLAN
import com.isem.thirtyonedaysofandroidai.domain.NOTES_BETWEEN
import com.isem.thirtyonedaysofandroidai.domain.REMEMBER
import com.isem.thirtyonedaysofandroidai.domain.SEARCH_NOTES
import com.isem.thirtyonedaysofandroidai.domain.SET_REMINDER
import com.isem.thirtyonedaysofandroidai.domain.StepOutcome
import com.isem.thirtyonedaysofandroidai.domain.ToolStep
import com.isem.thirtyonedaysofandroidai.presentation.components.AppCard
import com.isem.thirtyonedaysofandroidai.presentation.components.AppChip
import com.isem.thirtyonedaysofandroidai.presentation.components.AppTextField
import com.isem.thirtyonedaysofandroidai.presentation.components.BackIconButton
import com.isem.thirtyonedaysofandroidai.presentation.components.PlainIconButton
import com.isem.thirtyonedaysofandroidai.presentation.components.PrimaryButton
import com.isem.thirtyonedaysofandroidai.presentation.components.RetryingText
import com.isem.thirtyonedaysofandroidai.presentation.components.SecondaryButton
import com.isem.thirtyonedaysofandroidai.presentation.components.SendIconButton
import com.isem.thirtyonedaysofandroidai.presentation.components.text
import com.isem.thirtyonedaysofandroidai.presentation.theme.ThirtyOneDaysOfAndroidAITheme

/**
 * Day 19, the Assistant: the chat with small grey lines for what ran, and, while a tool waits, a card
 * above the field with the request in bold and Don't allow / Allow. The card has no close button and
 * Back doesn't answer it: only a choice does.
 */
@Composable
fun AssistantScreen(
    state: AssistantUiState,
    onBack: () -> Unit,
    onOpenTasks: () -> Unit,
    onDraft: (String) -> Unit,
    onSend: () -> Unit,
    onExample: (String) -> Unit,
    onRetry: () -> Unit,
    onAllow: () -> Unit,
    onDontAllow: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val listState = rememberLazyListState()
    LaunchedEffect(state.items.size, state.working, state.error) {
        val last = listState.layoutInfo.totalItemsCount - 1
        if (last >= 0 && (state.items.isNotEmpty() || state.working)) listState.animateScrollToItem(last)
    }
    Column(modifier = modifier.fillMaxSize().imePadding()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp),
        ) {
            BackIconButton(onClick = onBack, contentDescription = stringResource(R.string.yaad_back))
            Text(
                stringResource(R.string.assistant_title),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.weight(1f).semantics { heading() },
            )
            PlainIconButton(
                onClick = onOpenTasks,
                painter = painterResource(R.drawable.ic_checklist),
                contentDescription = stringResource(R.string.assistant_tasks),
            )
        }
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (state.items.isEmpty() && !state.working) {
                item {
                    Text(
                        stringResource(R.string.assistant_intro),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                item { Examples(onExample) }
            }
            items(state.items, key = { it.id }) { item -> ChatLine(item) }
            if (state.working) {
                item(key = "working") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Busy(stringResource(if (state.pending != null) R.string.assistant_waiting else R.string.assistant_thinking))
                        RetryingText(state.retrying)
                    }
                }
            }
            state.error?.let { error -> item(key = "error") { FailedCard(error, onRetry) } }
        }
        state.pending?.let { ApprovalCard(it, onAllow, onDontAllow) }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
        ) {
            AppTextField(
                value = state.draft,
                onValueChange = onDraft,
                label = stringResource(R.string.assistant_field),
                maxLines = 4,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { if (state.canSend) onSend() }),
                modifier = Modifier.weight(1f),
            )
            SendIconButton(onClick = onSend, contentDescription = stringResource(R.string.send), enabled = state.canSend)
        }
    }
}

@Composable
private fun Examples(onExample: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.assistant_examples), style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(R.string.assistant_example_1, R.string.assistant_example_2, R.string.assistant_example_3).forEach { id ->
                val text = stringResource(id)
                AppChip(selected = false, onClick = { onExample(text) }, label = text)
            }
        }
    }
}

@Composable
private fun ChatLine(item: ChatItem) {
    when (item) {
        is ChatItem.User -> QuestionBubble(item.text)
        is ChatItem.Step -> Text(
            stepText(item.step),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
        is ChatItem.Reply -> AppCard(modifier = Modifier.fillMaxWidth()) {
            // A model that only asks for another tool has no text: the Day 20 line says it all.
            if (item.text.isNotBlank() || !item.wantsAnotherTool) {
                Text(
                    item.text.ifBlank { stringResource(R.string.assistant_empty_reply) },
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
            if (item.wantsAnotherTool) {
                Text(
                    stringResource(R.string.assistant_another_tool),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = if (item.text.isNotBlank()) Modifier.padding(top = 6.dp) else Modifier,
                )
            }
        }
        is ChatItem.NotificationsOff -> AppCard(
            modifier = Modifier.fillMaxWidth(),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            borderColor = MaterialTheme.colorScheme.outlineVariant,
        ) {
            Text(stringResource(R.string.assistant_notifications_off), style = MaterialTheme.typography.bodyMedium)
        }
    }
}

/** The grey line for one tool call. */
@Composable
internal fun stepText(step: ToolStep): String = when (step.outcome) {
    StepOutcome.DONE -> when (step.tool) {
        SEARCH_NOTES -> step.found?.takeIf { it > 0 }?.let { pluralStringResource(R.plurals.step_searched, it, it) }
            ?: stringResource(R.string.step_searched_none)
        CREATE_TASK -> stringResource(if (step.status == "already exists") R.string.step_task_exists else R.string.step_task_added)
        SET_REMINDER -> stringResource(if (step.status == "already set") R.string.step_reminder_exists else R.string.step_reminder_set)
        MAKE_PLAN -> stringResource(R.string.step_plan_shown)
        NOTES_BETWEEN -> (step.found ?: 0).let { pluralStringResource(R.plurals.step_dated_notes, it, it) }
        LIST_TASKS -> (step.found ?: 0).let { pluralStringResource(R.plurals.step_open_tasks, it, it) }
        REMEMBER -> stringResource(R.string.step_remembered)
        else -> step.tool
    }
    StepOutcome.DECLINED -> stringResource(R.string.step_declined, toolLabel(step.tool))
    StepOutcome.FAILED -> stringResource(R.string.step_failed, toolLabel(step.tool), step.error.orEmpty())
    StepOutcome.NO_SUCH_TOOL -> stringResource(R.string.step_no_such_tool, step.tool)
}

@Composable
private fun toolLabel(tool: String): String = when (tool) {
    SEARCH_NOTES -> stringResource(R.string.step_tool_search)
    CREATE_TASK -> stringResource(R.string.step_tool_task)
    SET_REMINDER -> stringResource(R.string.step_tool_reminder)
    MAKE_PLAN -> stringResource(R.string.step_tool_plan)
    NOTES_BETWEEN -> stringResource(R.string.step_tool_dated)
    LIST_TASKS -> stringResource(R.string.step_tool_list)
    REMEMBER -> stringResource(R.string.step_tool_remember)
    else -> tool
}

/** Above the field until the user chooses. The Goals screen (Day 20) shows the same card. */
@Composable
internal fun ApprovalCard(pending: PendingApproval, onAllow: () -> Unit, onDontAllow: () -> Unit) {
    AppCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, bottom = 12.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
        borderColor = MaterialTheme.colorScheme.primary,
        borderWidth = 2.dp,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                stringResource(R.string.assistant_allow_title),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(pending.text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                SecondaryButton(onClick = onDontAllow, minHeight = 48.dp, modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.assistant_dont_allow))
                }
                PrimaryButton(onClick = onAllow, minHeight = 48.dp, modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.assistant_allow))
                }
            }
        }
    }
}

@Composable
private fun FailedCard(error: AiError, onRetry: () -> Unit) {
    AppCard(modifier = Modifier.fillMaxWidth(), borderColor = MaterialTheme.colorScheme.error) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                error.text(),
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.weight(1f),
            )
            SecondaryButton(onClick = onRetry, minHeight = 48.dp) { Text(stringResource(R.string.assistant_try_again)) }
        }
    }
}

// --- Previews ---

private val previewItems = listOf(
    ChatItem.User(1, "What bills do I have?"),
    ChatItem.Step(2, ToolStep(SEARCH_NOTES, StepOutcome.DONE, found = 3)),
    ChatItem.Reply(3, "You have an electricity bill of 1,840 UAH due on 2026-12-28 and a gas bill due on 2027-01-05."),
    ChatItem.User(4, "Remind me to pay the rent yesterday at 5"),
    ChatItem.Step(5, ToolStep(SET_REMINDER, StepOutcome.FAILED, error = "2026-12-18T17:00 is in the past. It is now 2026-12-19T10:12:30.")),
    ChatItem.Reply(6, "That time has already passed. When should I remind you instead?"),
    ChatItem.User(7, "Add a task to call the plumber"),
    ChatItem.Step(8, ToolStep(CREATE_TASK, StepOutcome.DECLINED, error = "The user said no. Don't try it again.")),
    ChatItem.Reply(9, "Okay, I didn't add the task."),
)

@Composable
private fun AssistantPreview(state: AssistantUiState) {
    ThirtyOneDaysOfAndroidAITheme {
        Surface { AssistantScreen(state, {}, {}, {}, {}, {}, {}, {}, {}) }
    }
}

@Preview(name = "Assistant, empty", showBackground = true, heightDp = 800)
@Composable
private fun AssistantEmptyPreview() = AssistantPreview(AssistantUiState())

@Preview(name = "Assistant, chat", showBackground = true, heightDp = 1100)
@Preview(name = "Assistant, chat, dark", showBackground = true, heightDp = 1100, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun AssistantChatPreview() = AssistantPreview(AssistantUiState(items = previewItems))

@Preview(name = "Assistant, Allow card", showBackground = true, heightDp = 800)
@Preview(name = "Assistant, Allow card, large font", showBackground = true, heightDp = 1100, fontScale = 1.5f)
@Composable
private fun AssistantApprovalPreview() = AssistantPreview(
    AssistantUiState(
        items = listOf(ChatItem.User(1, "Remind me to pay the rent tomorrow at 9")),
        working = true,
        pending = PendingApproval(SET_REMINDER, "Remind you: Pay the rent, at 2026-12-20 09:00"),
    )
)

@Preview(name = "Assistant, offline", showBackground = true, heightDp = 800)
@Composable
private fun AssistantOfflinePreview() = AssistantPreview(
    AssistantUiState(
        draft = "What bills do I have?",
        items = listOf(ChatItem.User(1, "What bills do I have?"), ChatItem.NotificationsOff(2)),
        error = AiError.OFFLINE,
    )
)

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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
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
import com.isem.thirtyonedaysofandroidai.domain.MAX_STEPS
import com.isem.thirtyonedaysofandroidai.domain.NOTES_BETWEEN
import com.isem.thirtyonedaysofandroidai.domain.REMEMBER
import com.isem.thirtyonedaysofandroidai.domain.SEARCH_NOTES
import com.isem.thirtyonedaysofandroidai.domain.SET_REMINDER
import com.isem.thirtyonedaysofandroidai.domain.StepOutcome
import com.isem.thirtyonedaysofandroidai.domain.StopReason
import com.isem.thirtyonedaysofandroidai.domain.ToolStep
import com.isem.thirtyonedaysofandroidai.domain.textOrNull
import com.isem.thirtyonedaysofandroidai.presentation.components.AppCard
import com.isem.thirtyonedaysofandroidai.presentation.components.AppChip
import com.isem.thirtyonedaysofandroidai.presentation.components.AppTextField
import com.isem.thirtyonedaysofandroidai.presentation.components.BackIconButton
import com.isem.thirtyonedaysofandroidai.presentation.components.PlainIconButton
import com.isem.thirtyonedaysofandroidai.presentation.components.PrimaryButton
import com.isem.thirtyonedaysofandroidai.presentation.components.RetryingText
import com.isem.thirtyonedaysofandroidai.presentation.components.SecondaryButton
import com.isem.thirtyonedaysofandroidai.presentation.components.text
import com.isem.thirtyonedaysofandroidai.presentation.theme.Amber
import com.isem.thirtyonedaysofandroidai.presentation.theme.AmberContainer
import com.isem.thirtyonedaysofandroidai.presentation.theme.AmberDarkContainer
import com.isem.thirtyonedaysofandroidai.presentation.theme.AmberLight
import com.isem.thirtyonedaysofandroidai.presentation.theme.OnAmberContainer
import com.isem.thirtyonedaysofandroidai.presentation.theme.OnAmberDarkContainer
import com.isem.thirtyonedaysofandroidai.presentation.theme.ThirtyOneDaysOfAndroidAITheme
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import java.text.NumberFormat

/** Day 20, Goals. What really changed comes from the code's record, never from the model's words. */
@Composable
fun GoalsScreen(
    state: GoalsUiState,
    onBack: () -> Unit,
    onOpenMemory: () -> Unit,
    onOpenTasks: () -> Unit,
    onDraft: (String) -> Unit,
    onStart: () -> Unit,
    onExample: (String) -> Unit,
    onStop: () -> Unit,
    onAllow: () -> Unit,
    onDontAllow: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val listState = rememberLazyListState()
    LaunchedEffect(state.rows.size, state.plan.size, state.end, state.running) {
        val last = listState.layoutInfo.totalItemsCount - 1
        if (last >= 0 && state.goal != null) listState.animateScrollToItem(last)
    }
    Column(modifier = modifier.fillMaxSize().imePadding()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp),
        ) {
            BackIconButton(onClick = onBack, contentDescription = stringResource(R.string.yaad_back))
            Text(
                stringResource(R.string.goals_title),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.weight(1f).semantics { heading() },
            )
            PlainIconButton(
                onClick = onOpenMemory,
                painter = painterResource(R.drawable.ic_lightbulb),
                contentDescription = stringResource(R.string.goals_memory),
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
            if (state.goal == null) {
                item {
                    Text(
                        stringResource(R.string.goals_intro, MAX_STEPS),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                item { Examples(onExample) }
            } else {
                item(key = "goal") { QuestionBubble(state.goal) }
            }
            if (state.plan.isNotEmpty()) item(key = "plan") { PlanCard(state.plan) }
            items(state.rows, key = { it.id }) { row -> TimelineLine(row) }
            if (state.running) {
                item(key = "working") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Busy(stringResource(if (state.pending != null) R.string.goals_waiting else R.string.goals_working))
                        if (state.steps > 0) Footer(state.steps, state.tokens)
                        RetryingText(state.retrying)
                    }
                }
            }
            if (state.notificationsOff) {
                item(key = "notifications") {
                    AppCard(
                        modifier = Modifier.fillMaxWidth(),
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        borderColor = MaterialTheme.colorScheme.outlineVariant,
                    ) {
                        Text(stringResource(R.string.assistant_notifications_off), style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
            state.end?.let { end ->
                item(key = "summary") {
                    if (end.stop != null) StoppedCard(end.stop, onRetry = onStart, canRetry = state.canStart) else SummaryCard(end.summary.orEmpty())
                }
                item(key = "changed") { ChangedCard(end.changes) }
                item(key = "footer") { Footer(end.steps, end.tokens) }
            }
        }
        state.pending?.let { ApprovalCard(it, onAllow, onDontAllow) }
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
        ) {
            AppTextField(
                value = state.draft,
                onValueChange = onDraft,
                label = stringResource(R.string.goals_field),
                maxLines = 3,
                enabled = !state.running,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                keyboardActions = KeyboardActions(onGo = { if (state.canStart) onStart() }),
                modifier = Modifier.fillMaxWidth(),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                // Always on screen, so the user always knows where it is.
                SecondaryButton(onClick = onStop, enabled = state.running, minHeight = 48.dp, modifier = Modifier.weight(1f)) {
                    Icon(painterResource(R.drawable.ic_stop), contentDescription = null, modifier = Modifier.size(18.dp))
                    Text(stringResource(R.string.goals_stop), modifier = Modifier.padding(start = 8.dp))
                }
                PrimaryButton(onClick = onStart, enabled = state.canStart, minHeight = 48.dp, modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.goals_start))
                }
            }
        }
    }
}

@Composable
private fun Examples(onExample: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.goals_examples), style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(R.string.goals_example_1, R.string.goals_example_2).forEach { id ->
                val text = stringResource(id)
                AppChip(selected = false, onClick = { onExample(text) }, label = text)
            }
        }
    }
}

/** The model's plan. The boxes stay empty: only the timeline and the record say what was really done. */
@Composable
private fun PlanCard(plan: List<String>) {
    AppCard(modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.goals_plan), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        plan.forEachIndexed { i, step ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = false, onCheckedChange = null, modifier = Modifier.padding(top = 6.dp, bottom = 6.dp, end = 12.dp))
                Text("${i + 1}. $step", style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
}

@Composable
private fun TimelineLine(row: TimelineRow) {
    val failed = row is TimelineRow.Done && row.step.outcome != StepOutcome.DONE
    val color = when {
        failed -> amber().border
        row is TimelineRow.Done -> MaterialTheme.colorScheme.onSurfaceVariant
        else -> MaterialTheme.colorScheme.onSurface
    }
    val tool = when (row) {
        is TimelineRow.Calling -> row.tool
        is TimelineRow.Done -> row.step.tool
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.padding(start = if (row is TimelineRow.Done) 36.dp else 0.dp),
    ) {
        Icon(painterResource(toolIcon(tool)), contentDescription = null, tint = color, modifier = Modifier.size(if (row is TimelineRow.Done) 18.dp else 24.dp))
        Text(
            when (row) {
                is TimelineRow.Calling -> callingText(row.tool, row.args)
                is TimelineRow.Done -> stepText(row.step)
            },
            style = if (row is TimelineRow.Done) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.bodyLarge,
            fontWeight = if (failed) FontWeight.SemiBold else null,
            color = color,
        )
    }
}

private fun toolIcon(tool: String): Int = when (tool) {
    SEARCH_NOTES -> R.drawable.ic_search
    NOTES_BETWEEN -> R.drawable.ic_event
    LIST_TASKS, CREATE_TASK -> R.drawable.ic_checklist
    SET_REMINDER -> R.drawable.ic_event
    MAKE_PLAN -> R.drawable.ic_flag
    REMEMBER -> R.drawable.ic_lightbulb
    else -> R.drawable.ic_smart_toy
}

/** Friendly words for a call: "Searching notes for “electricity bill”". */
@Composable
private fun callingText(tool: String, args: Map<String, JsonElement>): String = when (tool) {
    SEARCH_NOTES -> stringResource(R.string.goals_calling_search, args.textOrNull("query").orEmpty())
    NOTES_BETWEEN -> stringResource(R.string.goals_calling_dated, args.textOrNull("from").orEmpty(), args.textOrNull("to").orEmpty())
    LIST_TASKS -> stringResource(R.string.goals_calling_list)
    MAKE_PLAN -> stringResource(R.string.goals_calling_plan)
    CREATE_TASK -> stringResource(R.string.goals_calling_task, args.textOrNull("title").orEmpty())
    SET_REMINDER -> stringResource(R.string.goals_calling_reminder, args.textOrNull("message").orEmpty())
    REMEMBER -> stringResource(R.string.goals_calling_remember, args.textOrNull("fact").orEmpty())
    else -> stringResource(R.string.goals_calling_other, tool)
}

@Composable
private fun SummaryCard(text: String) {
    AppCard(modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.goals_summary), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        Text(
            text.ifBlank { stringResource(R.string.goals_no_summary) },
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.padding(top = 6.dp),
        )
    }
}

/** Never hidden: a stop is amber, with the reason in words. */
@Composable
private fun StoppedCard(why: StopReason, onRetry: () -> Unit, canRetry: Boolean) {
    val colors = amber()
    AppCard(
        modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
        borderColor = colors.border,
        containerColor = colors.container,
    ) {
        Text(
            stringResource(R.string.goals_stopped),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = colors.content,
        )
        Text(stopText(why), style = MaterialTheme.typography.bodyLarge, color = colors.content, modifier = Modifier.padding(top = 6.dp))
        // The offline and error texts say "tap Retry": this runs the goal in the field again, with a new chat.
        if (why is StopReason.Unreachable) {
            SecondaryButton(onClick = onRetry, enabled = canRetry, minHeight = 48.dp, modifier = Modifier.padding(top = 12.dp)) {
                Text(stringResource(R.string.assistant_try_again))
            }
        }
    }
}

@Composable
private fun stopText(why: StopReason): String = when (why) {
    is StopReason.Unreachable -> stringResource(R.string.goals_stop_unreachable, why.error.text())
    is StopReason.TokenLimit -> stringResource(R.string.goals_stop_tokens, NumberFormat.getIntegerInstance().format(why.tokens))
    is StopReason.Stuck -> stringResource(R.string.goals_stop_stuck, why.tool, why.times)
    is StopReason.StepLimit -> stringResource(R.string.goals_stop_steps, why.steps)
    StopReason.ByUser -> stringResource(R.string.goals_stop_by_you)
}

@Composable
private fun ChangedCard(changes: List<String>) {
    AppCard(modifier = Modifier.fillMaxWidth(), borderColor = MaterialTheme.colorScheme.primary) {
        Text(stringResource(R.string.goals_changed), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        if (changes.isEmpty()) {
            Text(
                stringResource(R.string.goals_nothing_changed),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 6.dp),
            )
        } else {
            changes.forEach { change ->
                Text("• $change", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 6.dp))
            }
        }
    }
}

@Composable
private fun Footer(steps: Int, tokens: Int) {
    Text(
        pluralStringResource(R.plurals.goals_footer, steps, steps, NumberFormat.getIntegerInstance().format(tokens)),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

private data class AmberColors(val border: Color, val container: Color, val content: Color)

/** The Day 15 «Please check» yellow, in light and dark. */
@Composable
private fun amber(): AmberColors {
    val dark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    return if (dark) AmberColors(AmberLight, AmberDarkContainer, OnAmberDarkContainer)
    else AmberColors(Amber, AmberContainer, OnAmberContainer)
}

// --- Previews ---

private fun json(vararg pairs: Pair<String, String>): Map<String, JsonElement> = pairs.associate { (k, v) -> k to JsonPrimitive(v) }

private val previewRows = listOf(
    TimelineRow.Calling(1, MAKE_PLAN, mapOf("steps" to JsonArray(listOf(JsonPrimitive("a"), JsonPrimitive("b"))))),
    TimelineRow.Done(2, ToolStep(MAKE_PLAN, StepOutcome.DONE, status = "shown")),
    TimelineRow.Calling(3, SEARCH_NOTES, json("query" to "electricity bill")),
    TimelineRow.Done(4, ToolStep(SEARCH_NOTES, StepOutcome.DONE, found = 2)),
    TimelineRow.Calling(5, LIST_TASKS, emptyMap()),
    TimelineRow.Done(6, ToolStep(LIST_TASKS, StepOutcome.DONE, found = 1)),
    TimelineRow.Calling(7, CREATE_TASK, json("title" to "Pay the electricity bill", "due" to "2026-12-28")),
    TimelineRow.Done(8, ToolStep(CREATE_TASK, StepOutcome.DONE, status = "created")),
    TimelineRow.Calling(9, SET_REMINDER, json("message" to "Pay the electricity bill", "when" to "2026-12-27T09:00")),
    TimelineRow.Done(10, ToolStep(SET_REMINDER, StepOutcome.DECLINED, error = "The user said no. Don't try it again.")),
)

private val previewPlan = listOf("Find the bills in my notes", "Check the task list", "Add a task for each bill", "Check the list again")

@Composable
private fun GoalsPreview(state: GoalsUiState) {
    ThirtyOneDaysOfAndroidAITheme {
        Surface { GoalsScreen(state, {}, {}, {}, {}, {}, {}, {}, {}, {}) }
    }
}

@Preview(name = "Goals, empty", showBackground = true, heightDp = 800)
@Composable
private fun GoalsEmptyPreview() = GoalsPreview(GoalsUiState())

@Preview(name = "Goals, running with Allow card", showBackground = true, heightDp = 1200)
@Composable
private fun GoalsRunningPreview() = GoalsPreview(
    GoalsUiState(
        draft = "Make sure I don't miss any bill this month",
        goal = "Make sure I don't miss any bill this month",
        running = true,
        plan = previewPlan,
        rows = previewRows.take(7),
        steps = 4,
        tokens = 3_480,
        pending = PendingApproval(CREATE_TASK, "Add task: Pay the electricity bill, due 2026-12-28"),
    )
)

@Preview(name = "Goals, answered", showBackground = true, heightDp = 1400)
@Preview(name = "Goals, answered, dark", showBackground = true, heightDp = 1400, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun GoalsAnsweredPreview() = GoalsPreview(
    GoalsUiState(
        draft = "Make sure I don't miss any bill this month",
        goal = "Make sure I don't miss any bill this month",
        plan = previewPlan,
        rows = previewRows,
        steps = 5,
        tokens = 6_200,
        end = GoalEnd(
            summary = "I found one bill: electricity, 1,840 UAH, due 2026-12-28. I added a task for it. You said no to the reminder, so none is set.",
            stop = null,
            changes = listOf("Add task: Pay the electricity bill, due 2026-12-28"),
            steps = 5,
            tokens = 6_200,
        ),
    )
)

@Preview(name = "Goals, stopped offline", showBackground = true, heightDp = 900)
@Preview(name = "Goals, stopped, large font", showBackground = true, heightDp = 1300, fontScale = 1.5f)
@Composable
private fun GoalsStoppedPreview() = GoalsPreview(
    GoalsUiState(
        draft = "Plan my week from my notes",
        goal = "Plan my week from my notes",
        rows = previewRows.take(4),
        steps = 2,
        tokens = 2_150,
        end = GoalEnd(null, StopReason.Unreachable(AiError.OFFLINE), emptyList(), 2, 2_150),
    )
)

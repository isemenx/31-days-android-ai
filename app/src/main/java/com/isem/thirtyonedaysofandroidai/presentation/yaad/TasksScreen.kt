package com.isem.thirtyonedaysofandroidai.presentation.yaad

import android.content.res.Configuration
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.isem.thirtyonedaysofandroidai.R
import com.isem.thirtyonedaysofandroidai.domain.TodoTask
import com.isem.thirtyonedaysofandroidai.presentation.components.AppCard
import com.isem.thirtyonedaysofandroidai.presentation.components.BackIconButton
import com.isem.thirtyonedaysofandroidai.presentation.theme.ThirtyOneDaysOfAndroidAITheme

/** Day 19, Tasks: the list the Assistant writes to. The whole row toggles its checkbox; overdue dates are red. */
@Composable
fun TasksScreen(
    state: TasksUiState,
    onBack: () -> Unit,
    onDone: (id: Long, done: Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxSize()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp),
        ) {
            BackIconButton(onClick = onBack, contentDescription = stringResource(R.string.yaad_back))
            Text(
                stringResource(R.string.tasks_title),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.semantics { heading() },
            )
        }
        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val tasks = state.tasks
            if (tasks != null && tasks.isEmpty()) {
                item {
                    Text(
                        stringResource(R.string.tasks_empty),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            items(tasks.orEmpty(), key = { it.task.id }) { row -> TaskLine(row, onDone) }
        }
    }
}

@Composable
private fun TaskLine(row: TaskRow, onDone: (Long, Boolean) -> Unit) {
    val task = row.task
    AppCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(start = 4.dp, end = 16.dp, top = 4.dp, bottom = 4.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .toggleable(value = task.done, role = Role.Checkbox, onValueChange = { onDone(task.id, it) }),
        ) {
            Checkbox(checked = task.done, onCheckedChange = null, modifier = Modifier.padding(12.dp))
            Column(modifier = Modifier.weight(1f).padding(vertical = 8.dp)) {
                Text(
                    task.title,
                    style = MaterialTheme.typography.bodyLarge,
                    textDecoration = if (task.done) TextDecoration.LineThrough else null,
                    color = if (task.done) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                )
                task.due?.let { due ->
                    Text(
                        stringResource(if (row.overdue) R.string.tasks_overdue else R.string.tasks_due, due),
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (row.overdue) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

// --- Previews ---

private val previewTasks = listOf(
    TaskRow(TodoTask(1, "Pay the electricity bill", "2026-12-15"), overdue = true),
    TaskRow(TodoTask(2, "Call the plumber", "2026-12-21"), overdue = false),
    TaskRow(TodoTask(3, "Renew the passport", null), overdue = false),
    TaskRow(TodoTask(4, "Buy a gift for Olena", "2026-12-10", done = true), overdue = false),
)

@Composable
private fun TasksPreview(state: TasksUiState) {
    ThirtyOneDaysOfAndroidAITheme { Surface { TasksScreen(state, {}, { _, _ -> }) } }
}

@Preview(name = "Tasks", showBackground = true, heightDp = 640)
@Preview(name = "Tasks, dark", showBackground = true, heightDp = 640, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Preview(name = "Tasks, large font", showBackground = true, heightDp = 900, fontScale = 1.5f)
@Composable
private fun TasksListPreview() = TasksPreview(TasksUiState(previewTasks))

@Preview(name = "Tasks, empty", showBackground = true, heightDp = 400)
@Composable
private fun TasksEmptyPreview() = TasksPreview(TasksUiState(emptyList()))

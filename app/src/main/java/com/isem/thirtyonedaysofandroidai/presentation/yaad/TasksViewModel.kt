package com.isem.thirtyonedaysofandroidai.presentation.yaad

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.isem.thirtyonedaysofandroidai.domain.TodoTask
import com.isem.thirtyonedaysofandroidai.domain.TaskStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate

/** A task as the list shows it: [overdue] is open and due before today. */
data class TaskRow(val task: TodoTask, val overdue: Boolean)

/** [tasks] is null until the list is read. */
data class TasksUiState(val tasks: List<TaskRow>? = null)

/** The task is overdue when it isn't done and its date is before [today]. A date that doesn't parse is never overdue. */
fun TodoTask.isOverdue(today: LocalDate): Boolean =
    !done && due?.let { runCatching { LocalDate.parse(it) }.getOrNull() }?.isBefore(today) == true

/** Day 19, Tasks: the to-do list the Assistant writes to, with checkboxes. */
class TasksViewModel(
    private val store: TaskStore,
    private val today: () -> LocalDate = LocalDate::now,
) : ViewModel() {

    private val _uiState = MutableStateFlow(TasksUiState())
    val uiState: StateFlow<TasksUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            store.all().collect { list ->
                val day = today()
                _uiState.update { it.copy(tasks = list.map { t -> TaskRow(t, t.isOverdue(day)) }) }
            }
        }
    }

    fun setDone(id: Long, done: Boolean) {
        viewModelScope.launch { store.setDone(id, done) }
    }
}

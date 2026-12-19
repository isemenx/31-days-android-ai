package com.isem.thirtyonedaysofandroidai.presentation.yaad

import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isFalse
import assertk.assertions.isTrue
import com.isem.thirtyonedaysofandroidai.domain.FakeTaskStore
import com.isem.thirtyonedaysofandroidai.domain.TodoTask
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import java.time.LocalDate

@OptIn(ExperimentalCoroutinesApi::class)
class TasksViewModelTest {

    private val today = LocalDate.of(2026, 12, 19)

    @BeforeEach
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterEach
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun `only open tasks due before today are overdue`() {
        assertThat(TodoTask(1, "a", "2026-12-18").isOverdue(today)).isTrue()
        assertThat(TodoTask(1, "a", "2026-12-19").isOverdue(today)).isFalse()
        assertThat(TodoTask(1, "a", "2026-12-18", done = true).isOverdue(today)).isFalse()
        assertThat(TodoTask(1, "a", null).isOverdue(today)).isFalse()
        assertThat(TodoTask(1, "a", "soon").isOverdue(today)).isFalse()
    }

    @Test
    fun `the list follows the store and a tick marks the task done`() = runTest {
        val store = FakeTaskStore(listOf(TodoTask(1, "Pay rent", "2026-12-15"), TodoTask(2, "Call the plumber", null)))
        val vm = TasksViewModel(store) { today }
        assertThat(vm.uiState.value.tasks!!.map { it.overdue }).containsExactly(true, false)
        vm.setDone(1, true)
        assertThat(vm.uiState.value.tasks!!.map { it.task.done to it.overdue }).containsExactly(true to false, false to false)
    }
}

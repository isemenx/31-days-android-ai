package com.isem.thirtyonedaysofandroidai.presentation.harness

import com.isem.thirtyonedaysofandroidai.domain.EngineReport
import com.isem.thirtyonedaysofandroidai.domain.HarnessColumn
import com.isem.thirtyonedaysofandroidai.domain.HarnessRow
import com.isem.thirtyonedaysofandroidai.domain.ModelFile
import com.isem.thirtyonedaysofandroidai.domain.TASKS
import com.isem.thirtyonedaysofandroidai.domain.Where
import com.isem.thirtyonedaysofandroidai.domain.bestMedians
import com.isem.thirtyonedaysofandroidai.domain.rows
import com.isem.thirtyonedaysofandroidai.domain.toCsv

/** An engine the next run can include: one per model file on the phone, plus the cloud. [model] is null for the cloud. */
data class HarnessOption(val label: String, val where: Where, val model: ModelFile? = null, val checked: Boolean = true)

/** One task's part of the results table: a row per engine, and which medians are best. */
data class TaskTable(val task: String, val rows: List<HarnessRow>, val best: Map<HarnessColumn, Set<Int>>)

const val MIN_RUNS = 3
const val MAX_RUNS = 10
const val DEFAULT_RUNS = 5

data class HarnessUiState(
    val options: List<HarnessOption> = emptyList(),
    /** Measured runs per task, after one warm-up. */
    val runsPerTask: Int = DEFAULT_RUNS,
    /** The current step, "Cloud · summary · run 3 of 5"; null when nothing runs. */
    val progress: String? = null,
    /** Every engine that finished, in the order they ran. */
    val reports: List<EngineReport> = emptyList(),
    /** True when the last run was stopped before every engine finished. */
    val stopped: Boolean = false,
) {
    val isRunning: Boolean get() = progress != null
    val canRun: Boolean get() = !isRunning && options.any { it.checked }

    /** Grouped by task, in the course's order; engines that never got ready have no rows. */
    val tables: List<TaskTable>
        get() {
            val rows = reports.flatMap { it.rows() }
            return TASKS.map { it.name }.filter { task -> rows.any { it.task == task } }.map { task ->
                val taskRows = rows.filter { it.task == task }
                TaskTable(task, taskRows, bestMedians(taskRows))
            }
        }

    val csv: String get() = reports.toCsv()
}

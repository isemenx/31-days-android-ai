package com.isem.thirtyonedaysofandroidai.presentation.harness

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.isem.thirtyonedaysofandroidai.domain.EngineReport
import com.isem.thirtyonedaysofandroidai.domain.InferenceEngine
import com.isem.thirtyonedaysofandroidai.domain.ModelFile
import com.isem.thirtyonedaysofandroidai.domain.ModelSlot
import com.isem.thirtyonedaysofandroidai.domain.Where
import com.isem.thirtyonedaysofandroidai.domain.rows
import com.isem.thirtyonedaysofandroidai.domain.runHarness
import com.isem.thirtyonedaysofandroidai.domain.toCsv
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

// Day 13: runs the ticked engines through runHarness on [background] (Dispatchers.Default), one at a
// time, and shows each engine's report as soon as it's done. Stop cancels the job; runHarness's
// finally closes the engine. [slot] (Day 11) makes a loaded chat or bench let its model go first.
class HarnessViewModel(
    private val findModels: () -> List<ModelFile>,
    private val newDeviceEngine: (ModelFile) -> InferenceEngine,
    private val newCloudEngine: () -> InferenceEngine,
    cloudName: String,
    private val background: CoroutineDispatcher,
    private val now: () -> Long,
    private val thermal: () -> Int,
    private val slot: ModelSlot = ModelSlot(),
    private val log: (String) -> Unit = {},
) : ViewModel() {

    private val cloud = HarnessOption(label = "Cloud · $cloudName", where = Where.CLOUD)
    private val _uiState = MutableStateFlow(HarnessUiState(options = listOf(cloud)))
    val uiState: StateFlow<HarnessUiState> = _uiState.asStateFlow()

    private var run: Job? = null

    init {
        refresh()
    }

    /** Reads the model folder again. Keeps the ticks of the engines that are still there. */
    fun refresh() {
        if (_uiState.value.isRunning) return
        viewModelScope.launch {
            val found = try {
                withContext(background) { findModels() }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                log("Reading the folder failed: ${e.message}")
                emptyList()
            }
            _uiState.update { state ->
                val unchecked = state.options.filterNot { it.checked }.map { it.label }.toSet()
                val devices = found.map { HarnessOption("Device · ${it.name}", Where.DEVICE, it) }
                state.copy(options = (devices + cloud).map { it.copy(checked = it.label !in unchecked) })
            }
        }
    }

    fun toggle(option: HarnessOption) {
        if (_uiState.value.isRunning) return
        _uiState.update { state ->
            state.copy(options = state.options.map { if (it.label == option.label) it.copy(checked = !it.checked) else it })
        }
    }

    fun setRuns(runs: Int) {
        if (_uiState.value.isRunning) return
        _uiState.update { it.copy(runsPerTask = runs.coerceIn(MIN_RUNS, MAX_RUNS)) }
    }

    fun runHarness() {
        val state = _uiState.value
        if (!state.canRun) return
        val chosen = state.options.filter { it.checked }
        val runs = state.runsPerTask
        _uiState.update { it.copy(reports = emptyList(), stopped = false, progress = chosen.first().label) }
        run = viewModelScope.launch {
            try {
                // The chat or the bench closes its model first. If either loads one during the run, the run stops.
                if (chosen.any { it.where == Where.DEVICE }) slot.take(this@HarnessViewModel) { run?.cancelAndJoin() }
                val engines = chosen.map { option -> option.model?.let(newDeviceEngine) ?: newCloudEngine() }
                val reports = withContext(background) {
                    runHarness(
                        engines = engines,
                        runs = runs,
                        now = now,
                        thermal = thermal,
                        onProgress = { step -> _uiState.update { it.copy(progress = step) } },
                        onReport = { report ->
                            logReport(report)
                            _uiState.update { it.copy(reports = it.reports + report) }
                        },
                    )
                }
                log("CSV\n${reports.toCsv()}")
            } catch (e: CancellationException) {
                _uiState.update { it.copy(stopped = true) }
                throw e
            } catch (e: Exception) {
                log("The harness failed: ${e.message}")
            } finally {
                withContext(NonCancellable) { slot.leave(this@HarnessViewModel) }
                _uiState.update { it.copy(progress = null) }
            }
        }
    }

    fun stop() {
        run?.cancel()
    }

    private fun logReport(report: EngineReport) {
        log("${report.engine}: cold start ${report.prepareMs} ms" + (report.prepareError?.let { " · failed: $it" } ?: ""))
        report.rows().forEach { row ->
            log(
                "${row.engine} · ${row.task}: first token ${row.ttftMedian ?: "—"} / p90 ${row.ttftP90 ?: "—"} ms · " +
                    "${row.tpsMedian?.let { String.format(Locale.US, "%.1f", it) } ?: "—"} tokens/s · " +
                    "total ${row.totalMedian ?: "—"} ms · errors ${row.errors}/${row.runs}",
            )
        }
        report.runs.filter { it.error != null }.forEach { log("${it.engine} · ${it.task}: ${it.error}") }
    }
}

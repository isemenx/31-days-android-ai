package com.isem.thirtyonedaysofandroidai.presentation.bench

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.isem.thirtyonedaysofandroidai.domain.Bench
import com.isem.thirtyonedaysofandroidai.domain.BenchStep
import com.isem.thirtyonedaysofandroidai.domain.ModelFile
import com.isem.thirtyonedaysofandroidai.domain.ModelSlot
import com.isem.thirtyonedaysofandroidai.domain.OnDeviceLlm
import com.isem.thirtyonedaysofandroidai.domain.bench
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

// Day 11: benches the checked models one after another. Each gets its own engine from [newLlm],
// which bench() closes before the next one loads. [slot] is shared with the On-device chat (Day 10):
// taking it closes the chat's model first, so two models are never in memory at once.
// [findModels] reads the folder, [memoryMb] is the app's PSS and [now] SystemClock.elapsedRealtime.
class BenchViewModel(
    private val folder: String,
    private val findModels: () -> List<ModelFile>,
    private val newLlm: () -> OnDeviceLlm,
    private val memoryMb: () -> Int,
    private val background: CoroutineDispatcher,
    private val now: () -> Long,
    private val slot: ModelSlot = ModelSlot(),
    private val log: (String) -> Unit = {},
) : ViewModel() {

    private val _uiState = MutableStateFlow(BenchUiState(folder = folder))
    val uiState: StateFlow<BenchUiState> = _uiState.asStateFlow()

    private var run: Job? = null

    init {
        refresh()
    }

    /** Reads the folder again, after an `adb push`. Keeps the ticks of files that are still there. */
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
                val unchecked = state.files.filterNot { it.checked }.map { it.model.file }.toSet()
                state.copy(files = found.map { BenchFile(it, checked = it.file !in unchecked) }, scanned = true)
            }
        }
    }

    fun toggle(model: ModelFile) {
        if (_uiState.value.isRunning) return
        _uiState.update { state ->
            state.copy(files = state.files.map { if (it.model == model) it.copy(checked = !it.checked) else it })
        }
    }

    /** One model at a time, the smallest first. A model that fails gets its column and the next one runs. */
    fun runBench() {
        val state = _uiState.value
        if (!state.canRun) return
        val models = state.files.filter { it.checked }.map { it.model }
        _uiState.update { it.copy(columns = emptyList(), progress = BenchProgress(models.first().name, BenchStep.Loading)) }
        run = viewModelScope.launch {
            try {
                for (model in models) {
                    val column = benchOne(model)
                    _uiState.update { it.copy(columns = it.columns + column) }
                }
            } finally {
                withContext(NonCancellable) { slot.leave(this@BenchViewModel) }
                _uiState.update { it.copy(progress = null) }
            }
        }
    }

    private suspend fun benchOne(model: ModelFile): BenchColumn {
        var loaded = false
        // The chat closes its model first. If the chat loads one during the run, the run stops.
        slot.take(this) { run?.cancelAndJoin() }
        return try {
            val result = withContext(background) {
                newLlm().bench(model, memoryMb = memoryMb, now = now) { step ->
                    if (step !is BenchStep.Loading) loaded = true
                    _uiState.update { it.copy(progress = BenchProgress(model.name, step)) }
                }
            }
            log(summary(result))
            result.answers.filterNot { it.passed }.forEach { log("${result.name} FAILED ${it.probe.question} -> ${it.answer}") }
            BenchColumn.Done(result)
        } catch (e: CancellationException) {
            throw e
        } catch (e: OutOfMemoryError) {
            log("${model.name}: out of memory")
            BenchColumn.Failed(model.name, model.sizeMb, BenchError.OUT_OF_MEMORY)
        } catch (e: Exception) {
            log("${model.name} failed: ${e.message}")
            BenchColumn.Failed(model.name, model.sizeMb, if (loaded) BenchError.FAILED else BenchError.LOAD_FAILED)
        }
    }

    private fun summary(b: Bench) =
        "${b.name}: ${b.fileMb} MB · ${b.backend} · load ${b.loadMs} ms · RAM ${b.ramMb} MB · " +
            "probes ${b.passed}/${b.total} · ${String.format(Locale.US, "%.1f", b.tokensPerSecond)} tokens/s"
}

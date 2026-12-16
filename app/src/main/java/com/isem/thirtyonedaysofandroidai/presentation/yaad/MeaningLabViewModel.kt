package com.isem.thirtyonedaysofandroidai.presentation.yaad

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.isem.thirtyonedaysofandroidai.domain.Gap
import com.isem.thirtyonedaysofandroidai.domain.DEFAULT_LIMIT
import com.isem.thirtyonedaysofandroidai.domain.LimitStore
import com.isem.thirtyonedaysofandroidai.domain.PairStore
import com.isem.thirtyonedaysofandroidai.domain.ScoredPair
import com.isem.thirtyonedaysofandroidai.domain.TEST_PAIRS
import com.isem.thirtyonedaysofandroidai.domain.TestPair
import com.isem.thirtyonedaysofandroidai.domain.TextEmbedder
import com.isem.thirtyonedaysofandroidai.domain.dot
import com.isem.thirtyonedaysofandroidai.domain.gap
import com.isem.thirtyonedaysofandroidai.domain.roundLimit
import com.isem.thirtyonedaysofandroidai.domain.scoreLines
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Locale

enum class LabWork { COMPARE, TEST_PAIRS, RESCORE }

data class MeaningLabUiState(
    val a: String = "",
    val b: String = "",
    val work: LabWork? = null,
    /** The slow first load of the model is running. */
    val loadingModel: Boolean = false,
    /** Pairs done of [total] while Run test pairs or Rescore all works. */
    val done: Int = 0,
    val total: Int = TEST_PAIRS.size,
    /** The last Compare's score. */
    val score: Float? = null,
    /** Highest score first, from Room. */
    val history: List<ScoredPair> = emptyList(),
    val gap: Gap = Gap(null, null),
    val noModel: Boolean = false,
    val error: String? = null,
    /** What failed, so Retry runs the same thing again. */
    val failed: LabWork? = null,
    /** The limit Similar notes uses: [DEFAULT_LIMIT] until it is changed here. */
    val limit: Float = DEFAULT_LIMIT,
) {
    /** The middle of a clear gap as the screen shows it; null while a "different" pair scores above a "same" one. */
    val suggestedLimit: Float? get() = gap.takeIf { it.isClear }?.middle

    /** The suggested limit to offer: null when there is none or the slider already sits on it. */
    val offeredLimit: Float? get() = suggestedLimit?.takeIf { roundLimit(it) != roundLimit(limit) }
    val canCompare: Boolean get() = work == null && a.isNotBlank() && b.isNotBlank()
}

/**
 * Day 16, the Meaning lab: compare two sentences, label each pair "Same meaning" and read the gap
 * between the lowest SAME and the highest diff. Your limit goes in the middle.
 */
class MeaningLabViewModel(
    private val store: PairStore,
    private val embedder: TextEmbedder,
    private val limits: LimitStore,
    private val testPairs: List<TestPair> = TEST_PAIRS,
    private val log: (String) -> Unit = {},
    /** Typed sentences reach the log only in debug builds, like Yaad's note values (Day 15). */
    private val logText: Boolean = true,
) : ViewModel() {

    private val _uiState = MutableStateFlow(MeaningLabUiState(total = testPairs.size))
    val uiState: StateFlow<MeaningLabUiState> = _uiState.asStateFlow()

    private var job: Job? = null

    init {
        viewModelScope.launch {
            store.all().collect { pairs -> _uiState.update { it.copy(history = pairs, gap = pairs.gap()) } }
        }
        viewModelScope.launch { limits.limit.collect { limit -> _uiState.update { it.copy(limit = limit) } } }
    }

    fun onA(text: String) = _uiState.update { it.copy(a = text) }
    fun onB(text: String) = _uiState.update { it.copy(b = text) }

    /** Scores the two sentences and adds the pair to the history, labelled "different" until switched. */
    fun compare() {
        val state = _uiState.value
        if (!state.canCompare) return
        run(LabWork.COMPARE) {
            val a = state.a.trim()
            val b = state.b.trim()
            val score = dot(embedder.forSimilarity(a), embedder.forSimilarity(b))
            log(if (logText) "%.2f  %s | %s".format(Locale.US, score, a, b) else "%.2f".format(Locale.US, score))
            store.add(ScoredPair(a = a, b = b, score = score, same = false))
            _uiState.update { it.copy(score = score) }
        }
    }

    /** The course's scorePairs: every test pair goes into the history with its label, and to the log. */
    fun runTestPairs() {
        if (_uiState.value.work != null) return
        run(LabWork.TEST_PAIRS, total = testPairs.size) {
            val scores = testPairs.mapIndexed { i, p ->
                val score = dot(embedder.forSimilarity(p.a), embedder.forSimilarity(p.b))
                store.add(ScoredPair(a = p.a, b = p.b, score = score, same = p.same))
                _uiState.update { it.copy(done = i + 1, loadingModel = false) }
                p to score
            }
            scoreLines(scores).forEach(log)
        }
    }

    /** Scores every pair in the history again, with the model on the phone now. Labels stay. */
    fun rescoreAll() {
        val pairs = _uiState.value.history
        if (_uiState.value.work != null || pairs.isEmpty()) return
        run(LabWork.RESCORE, total = pairs.size) {
            val scores = pairs.mapIndexed { i, p ->
                val score = dot(embedder.forSimilarity(p.a), embedder.forSimilarity(p.b))
                store.setScore(p.id, score)
                _uiState.update { it.copy(done = i + 1, loadingModel = false) }
                TestPair(p.a, p.b, p.same) to score
            }
            // Only the gap: the history may hold sentences the user typed.
            scoreLines(scores).takeLast(2).forEach(log)
        }
    }

    /** Moves the limit Similar notes uses; it is kept between launches. */
    fun setLimit(value: Float) {
        val limit = roundLimit(value)
        _uiState.update { it.copy(limit = limit) }
        viewModelScope.launch { limits.set(limit) }
    }

    /** Puts the limit in the middle of the gap. */
    fun useSuggestedLimit() {
        _uiState.value.suggestedLimit?.let(::setLimit)
    }

    fun setSame(id: Long, same: Boolean) {
        viewModelScope.launch { store.setSame(id, same) }
    }

    fun clearHistory() {
        if (_uiState.value.work != null) return
        viewModelScope.launch {
            store.clear()
            _uiState.update { it.copy(score = null) }
        }
    }

    /** Runs again whatever failed: Compare or Run test pairs. */
    fun retry() {
        when (_uiState.value.failed) {
            LabWork.COMPARE -> compare()
            LabWork.TEST_PAIRS -> runTestPairs()
            LabWork.RESCORE -> rescoreAll()
            null -> Unit
        }
    }

    /** Check again after pushing the model file. */
    fun checkModel() = _uiState.update { it.copy(noModel = !embedder.isAvailable, error = null) }

    private fun run(work: LabWork, total: Int = 0, block: suspend () -> Unit) {
        if (job?.isActive == true) return
        if (!embedder.isAvailable) {
            _uiState.update { it.copy(noModel = true) }
            return
        }
        _uiState.update {
            it.copy(
                work = work, loadingModel = !embedder.isLoaded, done = 0, total = total,
                noModel = false, error = null, failed = null,
            )
        }
        job = viewModelScope.launch {
            try {
                embedder.using { block() }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(error = e.reason(), failed = work) }
            } catch (e: OutOfMemoryError) {
                _uiState.update { it.copy(error = e.reason(), failed = work) }
            } finally {
                _uiState.update { it.copy(work = null, loadingModel = false) }
            }
        }
    }
}

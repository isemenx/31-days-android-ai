package com.isem.thirtyonedaysofandroidai.presentation.sampling

import androidx.lifecycle.ViewModel
import com.isem.thirtyonedaysofandroidai.domain.pick
import com.isem.thirtyonedaysofandroidai.domain.probabilities
import com.isem.thirtyonedaysofandroidai.domain.scores
import com.isem.thirtyonedaysofandroidai.domain.shortlist
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * One bar on the playground. For a kept word [probability] is its final chance after the cut;
 * for a word removed by Top-K / Top-P it is the softmax chance it had before the cut.
 */
data class WordBar(val word: String, val probability: Double, val kept: Boolean)

/** Starting points for common use cases. Values sit on the slider steps. */
enum class SamplingPreset(val temperature: Double, val topK: Int, val topP: Double) {
    Facts(0.1, 1, 1.0),
    Summary(0.4, 3, 0.8),
    Chat(0.8, 6, 0.9),
    Brainstorm(1.3, 6, 1.0),
}

data class SamplingUiState(
    val temperature: Double = 1.0,
    val topK: Int = 6,
    val topP: Double = 1.0,
    val bars: List<WordBar> = emptyList(),
    /** Word to how many times it was picked, most picked first. Null until "Pick 20 words". */
    val picks: List<Pair<String, Int>>? = null,
    /** The last word drawn; it fills the blank in the sentence. */
    val lastPick: String? = null,
    /** True when picks were cleared because a setting changed. */
    val settingsChanged: Boolean = false,
) {
    val activePreset: SamplingPreset?
        get() = SamplingPreset.entries.firstOrNull {
            it.temperature == temperature && it.topK == topK && it.topP == topP
        }
}

// Koin builds it with the default Random; tests pass a seeded one.
class SamplingViewModel(private val random: Random = Random) : ViewModel() {

    private val _uiState = MutableStateFlow(withBars(SamplingUiState()))
    val uiState: StateFlow<SamplingUiState> = _uiState.asStateFlow()

    fun setTemperature(value: Double) =
        updateSettings { it.copy(temperature = value.roundToTenth().coerceIn(0.1, 2.0)) }

    fun setTopK(value: Int) = updateSettings { it.copy(topK = value.coerceIn(1, scores.size)) }

    fun setTopP(value: Double) =
        updateSettings { it.copy(topP = value.roundToTenth().coerceIn(0.1, 1.0)) }

    fun applyPreset(preset: SamplingPreset) = updateSettings {
        it.copy(temperature = preset.temperature, topK = preset.topK, topP = preset.topP)
    }

    fun pickWords(count: Int = PICK_COUNT) {
        val state = _uiState.value
        val words = shortlist(probabilities(scores, state.temperature), state.topK, state.topP)
        val drawn = List(count) { pick(words, random) }
        val picks = drawn
            .groupingBy { it }.eachCount()
            .toList()
            .sortedByDescending { it.second }
        _uiState.update {
            it.copy(picks = picks, lastPick = drawn.last(), settingsChanged = false)
        }
    }

    // Old picks belong to the old settings, so they are cleared.
    private fun updateSettings(change: (SamplingUiState) -> SamplingUiState) {
        _uiState.update { old ->
            val new = change(old)
            if (new == old) return@update old
            withBars(
                new.copy(
                    picks = null,
                    lastPick = null,
                    settingsChanged = old.settingsChanged || old.picks != null,
                ),
            )
        }
    }

    private fun withBars(state: SamplingUiState): SamplingUiState {
        val all = probabilities(scores, state.temperature)
        val kept = shortlist(all, state.topK, state.topP).toMap()
        val bars = all.map { (word, p) ->
            val final = kept[word]
            WordBar(word, final ?: p, kept = final != null)
        }
        return state.copy(bars = bars)
    }

    private fun Double.roundToTenth() = (this * 10).roundToInt() / 10.0

    private companion object {
        const val PICK_COUNT = 20
    }
}

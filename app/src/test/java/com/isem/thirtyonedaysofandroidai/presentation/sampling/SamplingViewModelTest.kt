package com.isem.thirtyonedaysofandroidai.presentation.sampling

import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isCloseTo
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isGreaterThan
import assertk.assertions.isNull
import assertk.assertions.isTrue
import com.isem.thirtyonedaysofandroidai.domain.probabilities
import com.isem.thirtyonedaysofandroidai.domain.scores
import org.junit.jupiter.api.Test
import kotlin.random.Random

class SamplingViewModelTest {

    private val viewModel = SamplingViewModel(Random(seed = 7))
    private val state get() = viewModel.uiState.value

    private val keptWords get() = state.bars.filter { it.kept }.map { it.word }

    @Test
    fun `starts at temperature 1 with every word kept`() {
        assertThat(state.temperature).isEqualTo(1.0)
        assertThat(state.topK).isEqualTo(6)
        assertThat(state.topP).isEqualTo(1.0)
        assertThat(keptWords).containsExactly("flexible", "open", "fun", "everywhere", "chaotic", "purple")
        assertThat(state.picks).isNull()
    }

    @Test
    fun `kept bars add up to 1`() {
        viewModel.setTopK(3)

        assertThat(state.bars.filter { it.kept }.sumOf { it.probability }).isCloseTo(1.0, 1e-9)
    }

    @Test
    fun `temperature change updates the bars straight away`() {
        val before = state.bars.first().probability

        viewModel.setTemperature(0.3)

        assertThat(state.temperature).isEqualTo(0.3)
        assertThat(state.bars.first().probability).isGreaterThan(before)
    }

    @Test
    fun `top-K greys out the words past K`() {
        viewModel.setTopK(2)

        assertThat(keptWords).containsExactly("flexible", "open")
        val cut = state.bars.first { it.word == "fun" }
        assertThat(cut.kept).isFalse()
        assertThat(cut.probability).isCloseTo(probabilities(scores, 1.0)[2].second, 1e-9)
    }

    @Test
    fun `top-P greys out the tail`() {
        viewModel.setTopP(0.5)

        assertThat(keptWords).containsExactly("flexible", "open")
    }

    @Test
    fun `slider values snap to tenths and stay in range`() {
        viewModel.setTemperature(0.73)
        assertThat(state.temperature).isEqualTo(0.7)

        viewModel.setTemperature(5.0)
        assertThat(state.temperature).isEqualTo(2.0)

        viewModel.setTopP(0.0)
        assertThat(state.topP).isEqualTo(0.1)

        viewModel.setTopK(9)
        assertThat(state.topK).isEqualTo(6)

        viewModel.setTopK(0)
        assertThat(state.topK).isEqualTo(1)
    }

    @Test
    fun `pick 20 words counts add up to 20`() {
        viewModel.pickWords()

        assertThat(state.picks!!.sumOf { it.second }).isEqualTo(20)
    }

    @Test
    fun `picks are listed most picked first`() {
        viewModel.setTemperature(2.0)

        viewModel.pickWords()

        val counts = state.picks!!.map { it.second }
        assertThat(counts).isEqualTo(counts.sortedDescending())
    }

    @Test
    fun `top-K 1 picks flexible 20 times`() {
        viewModel.setTemperature(2.0)
        viewModel.setTopK(1)

        viewModel.pickWords()

        assertThat(state.picks).isEqualTo(listOf("flexible" to 20))
    }

    @Test
    fun `picks only come from the kept words`() {
        viewModel.setTemperature(2.0)
        viewModel.setTopK(3)

        viewModel.pickWords(count = 500)

        assertThat(state.picks!!.map { it.first }.toSet())
            .isEqualTo(setOf("flexible", "open", "fun"))
    }

    @Test
    fun `changing a setting clears the old picks`() {
        viewModel.pickWords()

        viewModel.setTopP(0.8)

        assertThat(state.picks).isNull()
    }

    @Test
    fun `starts with no picks, no last pick and no settings-changed hint`() {
        assertThat(state.lastPick).isNull()
        assertThat(state.settingsChanged).isFalse()
        assertThat(state.activePreset).isNull()
    }

    @Test
    fun `preset sets all three values and recomputes the bars`() {
        viewModel.applyPreset(SamplingPreset.Facts)

        assertThat(state.temperature).isEqualTo(0.1)
        assertThat(state.topK).isEqualTo(1)
        assertThat(state.topP).isEqualTo(1.0)
        assertThat(keptWords).containsExactly("flexible")
    }

    @Test
    fun `active preset follows the preset and clears after a manual change`() {
        viewModel.applyPreset(SamplingPreset.Summary)
        assertThat(state.activePreset).isEqualTo(SamplingPreset.Summary)

        viewModel.setTemperature(0.5)

        assertThat(state.activePreset).isNull()
    }

    @Test
    fun `active preset is found when sliders reach its values by hand`() {
        viewModel.setTemperature(0.8)
        viewModel.setTopP(0.9)

        assertThat(state.activePreset).isEqualTo(SamplingPreset.Chat)
    }

    @Test
    fun `every preset sits on the slider steps`() {
        SamplingPreset.entries.forEach { preset ->
            viewModel.setTemperature(preset.temperature)
            viewModel.setTopK(preset.topK)
            viewModel.setTopP(preset.topP)

            assertThat(state.activePreset).isEqualTo(preset)
        }
    }

    @Test
    fun `preset clears the old picks and the last pick`() {
        viewModel.pickWords()

        viewModel.applyPreset(SamplingPreset.Brainstorm)

        assertThat(state.picks).isNull()
        assertThat(state.lastPick).isNull()
        assertThat(state.settingsChanged).isTrue()
    }

    @Test
    fun `last pick fills the blank and comes from the kept words`() {
        viewModel.setTopK(1)

        viewModel.pickWords()

        assertThat(state.lastPick).isEqualTo("flexible")
    }

    @Test
    fun `settings changed is set only when picks were cleared`() {
        viewModel.setTopP(0.8)
        assertThat(state.settingsChanged).isFalse()

        viewModel.pickWords()
        viewModel.setTopP(0.5)
        assertThat(state.settingsChanged).isTrue()

        viewModel.setTopK(3)
        assertThat(state.settingsChanged).isTrue()

        viewModel.pickWords()
        assertThat(state.settingsChanged).isFalse()
    }

    @Test
    fun `slider move that lands on the same step keeps the picks`() {
        viewModel.pickWords()
        val picks = state.picks

        viewModel.setTemperature(1.02)

        assertThat(state.picks).isEqualTo(picks)
        assertThat(state.settingsChanged).isFalse()
    }
}

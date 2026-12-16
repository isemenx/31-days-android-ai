package com.isem.thirtyonedaysofandroidai.presentation.yaad

import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.hasSize
import assertk.assertions.isCloseTo
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isNotNull
import assertk.assertions.isNull
import assertk.assertions.isTrue
import com.isem.thirtyonedaysofandroidai.domain.FakeLimitStore
import com.isem.thirtyonedaysofandroidai.domain.FakePairStore
import com.isem.thirtyonedaysofandroidai.domain.DEFAULT_LIMIT
import com.isem.thirtyonedaysofandroidai.domain.FakeTextEmbedder
import com.isem.thirtyonedaysofandroidai.domain.TestPair
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class MeaningLabViewModelTest {

    @BeforeEach
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterEach
    fun tearDown() = Dispatchers.resetMain()

    private val vectors = mapOf(
        "Dentist at 5" to floatArrayOf(1f, 0f),
        "Doctor visit" to floatArrayOf(0.8f, 0.6f), // 0.80
        "Grocery list" to floatArrayOf(0.2f, 0.98f), // ~0.2
        "Pay the rent" to floatArrayOf(0f, 1f),
        "Don't pay the rent" to floatArrayOf(0.1f, 0.99f), // ~0.99
    )
    private val pairs = listOf(
        TestPair("Dentist at 5", "Doctor visit", true),
        TestPair("Dentist at 5", "Grocery list", false),
        TestPair("Pay the rent", "Don't pay the rent", false),
    )
    private val store = FakePairStore()
    private val limits = FakeLimitStore()

    private fun lab(embedder: FakeTextEmbedder = FakeTextEmbedder(vectors), log: (String) -> Unit = {}) =
        MeaningLabViewModel(store, embedder, limits, testPairs = pairs, log = log)

    @Test
    fun `Compare scores the two sentences and adds them to the history as different`() {
        val lines = mutableListOf<String>()
        val vm = lab(log = { lines += it })
        vm.onA("  Dentist at 5 ")
        vm.onB("Doctor visit")

        vm.compare()

        val state = vm.uiState.value
        assertThat(state.score!!).isCloseTo(0.8f, 1e-4f)
        assertThat(state.history).hasSize(1)
        assertThat(state.history[0].a).isEqualTo("Dentist at 5")
        assertThat(state.history[0].same).isFalse()
        assertThat(state.work).isNull()
        assertThat(lines).containsExactly("0.80  Dentist at 5 | Doctor visit")
    }

    @Test
    fun `Compare needs both sentences`() {
        val embedder = FakeTextEmbedder(vectors)
        val vm = lab(embedder)
        vm.onA("Dentist at 5")
        vm.onB("   ")
        assertThat(vm.uiState.value.canCompare).isFalse()

        vm.compare()

        assertThat(embedder.calls).isEqualTo(0)
        assertThat(vm.uiState.value.history).hasSize(0)
    }

    @Test
    fun `a second Compare while the first works is ignored`() {
        val gate = CompletableDeferred<Unit>()
        val embedder = FakeTextEmbedder(vectors, gate = gate)
        val vm = lab(embedder)
        vm.onA("Dentist at 5")
        vm.onB("Doctor visit")

        vm.compare()
        assertThat(vm.uiState.value.work).isEqualTo(LabWork.COMPARE)
        assertThat(vm.uiState.value.loadingModel).isTrue()
        assertThat(vm.uiState.value.canCompare).isFalse()
        vm.compare()
        vm.runTestPairs()
        gate.complete(Unit)

        assertThat(store.pairs.value).hasSize(1)
    }

    @Test
    fun `Run test pairs adds every pair with its label and logs the course's lines`() {
        val lines = mutableListOf<String>()
        val vm = lab(log = { lines += it })

        vm.runTestPairs()

        val state = vm.uiState.value
        assertThat(state.history.map { it.same }).containsExactly(false, true, false)
        assertThat(state.done).isEqualTo(3)
        assertThat(state.gap.lowestSame!!).isCloseTo(0.8f, 1e-4f)
        assertThat(state.gap.highestDiff!!).isCloseTo(0.99f, 1e-2f)
        assertThat(state.gap.isClear).isFalse()
        assertThat(lines.first()).isEqualTo("0.99 diff  Pay the rent | Don't pay the rent")
        assertThat(lines.takeLast(2)).containsExactly("Lowest SAME: 0.80", "Highest diff: 0.99")
    }

    @Test
    fun `switching a pair to Same meaning changes the gap`() {
        val vm = lab()
        vm.runTestPairs()
        val rent = vm.uiState.value.history.first { it.a == "Pay the rent" }

        vm.setSame(rent.id, true)

        val gap = vm.uiState.value.gap
        assertThat(gap.highestDiff!!).isCloseTo(0.2f, 1e-2f)
        assertThat(gap.isClear).isTrue()
    }

    @Test
    fun `the limit starts at the stored one and moves in hundredths, kept in the store`() {
        val vm = lab()
        assertThat(vm.uiState.value.limit).isEqualTo(DEFAULT_LIMIT)

        vm.setLimit(0.7349f)

        assertThat(vm.uiState.value.limit).isEqualTo(0.73f)
        assertThat(limits.limit.value).isEqualTo(0.73f)
    }

    @Test
    fun `the suggested limit is the middle of a clear gap, and there is none before`() {
        val vm = lab()
        assertThat(vm.uiState.value.suggestedLimit).isNull()
        vm.runTestPairs()
        assertThat(vm.uiState.value.suggestedLimit).isNull() // the rent pair (diff, 0.99) is above 0.80
        val rent = vm.uiState.value.history.first { it.a == "Pay the rent" }
        vm.setSame(rent.id, true) // now SAME: 0.80 and 0.99, diff: 0.20

        vm.useSuggestedLimit()

        assertThat(vm.uiState.value.limit).isEqualTo(0.5f)
        assertThat(limits.limit.value).isEqualTo(0.5f)
    }

    @Test
    fun `the suggested limit is offered only while the slider sits elsewhere`() {
        val vm = lab()
        vm.runTestPairs()
        val rent = vm.uiState.value.history.first { it.a == "Pay the rent" }
        vm.setSame(rent.id, true) // a clear gap: suggested 0.50
        vm.setLimit(0.7f)
        assertThat(vm.uiState.value.offeredLimit).isEqualTo(0.5f)

        vm.useSuggestedLimit()
        assertThat(vm.uiState.value.limit).isEqualTo(0.5f)
        assertThat(vm.uiState.value.offeredLimit).isNull()

        vm.setLimit(0.5049f) // rounds to the same hundredth
        assertThat(vm.uiState.value.offeredLimit).isNull()
        vm.setLimit(0.51f)
        assertThat(vm.uiState.value.offeredLimit).isEqualTo(0.5f)
    }

    @Test
    fun `nothing is offered without a clear gap`() {
        val vm = lab()
        vm.runTestPairs() // the rent pair (diff, 0.99) is above 0.80
        assertThat(vm.uiState.value.offeredLimit).isNull()
    }

    @Test
    fun `Rescore all scores every pair again and keeps the labels`() {
        val vm = lab()
        vm.runTestPairs()
        store.pairs.value = store.pairs.value.map { it.copy(score = 0f) }

        vm.rescoreAll()

        val history = vm.uiState.value.history
        assertThat(history.map { it.score > 0.1f }).containsExactly(true, true, true)
        assertThat(history.map { it.same }).containsExactly(false, true, false)
        assertThat(vm.uiState.value.done).isEqualTo(3)
        assertThat(vm.uiState.value.work).isNull()
    }

    @Test
    fun `Rescore all logs the gap of the new scores, not the old ones`() {
        val lines = mutableListOf<String>()
        val vm = lab(log = { lines += it })
        vm.runTestPairs()
        store.pairs.value = store.pairs.value.map { it.copy(score = 0f) }
        lines.clear()

        vm.rescoreAll()

        assertThat(lines).containsExactly("Lowest SAME: 0.80", "Highest diff: 0.99")
    }

    @Test
    fun `Rescore all with an empty history does nothing`() {
        val embedder = FakeTextEmbedder(vectors)
        lab(embedder).rescoreAll()
        assertThat(embedder.calls).isEqualTo(0)
    }

    @Test
    fun `Clear history empties it and forgets the last score`() {
        val vm = lab()
        vm.onA("Dentist at 5")
        vm.onB("Doctor visit")
        vm.compare()

        vm.clearHistory()

        assertThat(vm.uiState.value.history).hasSize(0)
        assertThat(vm.uiState.value.score).isNull()
    }

    @Test
    fun `a missing model shows the adb card and nothing is scored until Check again finds it`() {
        val embedder = FakeTextEmbedder(vectors, available = false)
        val vm = lab(embedder)
        vm.onA("Dentist at 5")
        vm.onB("Doctor visit")

        vm.compare()
        assertThat(vm.uiState.value.noModel).isTrue()
        assertThat(embedder.calls).isEqualTo(0)

        embedder.available = true
        vm.checkModel()
        assertThat(vm.uiState.value.noModel).isFalse()
        vm.compare()
        assertThat(vm.uiState.value.score).isNotNull()
    }

    @Test
    fun `a release build logs only the score, not the typed sentences`() {
        val lines = mutableListOf<String>()
        val vm = MeaningLabViewModel(store, FakeTextEmbedder(vectors), limits, testPairs = pairs, log = { lines += it }, logText = false)
        vm.onA("Dentist at 5")
        vm.onB("Doctor visit")

        vm.compare()

        assertThat(lines).containsExactly("0.80")
    }

    @Test
    fun `Retry after a failed test run runs the test pairs again, even with empty fields`() {
        val embedder = FakeTextEmbedder(vectors, error = IllegalStateException("load failed"))
        val vm = lab(embedder)
        vm.runTestPairs()
        assertThat(vm.uiState.value.failed).isEqualTo(LabWork.TEST_PAIRS)

        embedder.error = null
        vm.retry()

        assertThat(vm.uiState.value.error).isNull()
        assertThat(vm.uiState.value.failed).isNull()
        assertThat(store.pairs.value).hasSize(3)
    }

    @Test
    fun `an embedder error is shown and the lab can try again`() {
        val embedder = FakeTextEmbedder(vectors, error = IllegalStateException("boom"))
        val vm = lab(embedder)
        vm.onA("Dentist at 5")
        vm.onB("Doctor visit")

        vm.compare()
        assertThat(vm.uiState.value.error).isEqualTo("boom")
        assertThat(vm.uiState.value.work).isNull()
        assertThat(store.pairs.value).hasSize(0)

        assertThat(vm.uiState.value.failed).isEqualTo(LabWork.COMPARE)
        embedder.error = null
        vm.retry()
        assertThat(vm.uiState.value.error).isNull()
        assertThat(store.pairs.value).hasSize(1)
    }
}

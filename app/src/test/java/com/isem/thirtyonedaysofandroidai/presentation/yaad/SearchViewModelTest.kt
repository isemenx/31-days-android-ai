package com.isem.thirtyonedaysofandroidai.presentation.yaad

import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isNotNull
import assertk.assertions.isTrue
import com.isem.thirtyonedaysofandroidai.domain.FakeChunkStore
import com.isem.thirtyonedaysofandroidai.domain.FakeIndexScheduler
import com.isem.thirtyonedaysofandroidai.domain.FakeMeaningNoteStore
import com.isem.thirtyonedaysofandroidai.domain.FakeTextEmbedder
import com.isem.thirtyonedaysofandroidai.domain.NoteIndex
import com.isem.thirtyonedaysofandroidai.domain.SearchMode
import com.isem.thirtyonedaysofandroidai.domain.chunk
import com.isem.thirtyonedaysofandroidai.domain.plainNote
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SearchViewModelTest {

    private val dispatcher = StandardTestDispatcher()
    private val notes = FakeMeaningNoteStore(
        listOf(plainNote(1, "Dentist", "Dentist at 5 on Friday"), plainNote(2, "Groceries", "Buy milk and eggs"))
    )
    private val chunks = FakeChunkStore().apply {
        chunks.value = listOf(
            chunk(1, "Dentist at 5 on Friday", 1f, 0f, 0f),
            chunk(1, "Bring the X-ray to the dentist", 0.9f, 0.1f, 0f),
            chunk(2, "Buy milk and eggs", 0f, 1f, 0f),
        )
    }
    private val embedder = FakeTextEmbedder(
        mapOf("doctor" to floatArrayOf(1f, 0f, 0f), "milk" to floatArrayOf(0f, 1f, 0f))
    )
    private val scheduler = FakeIndexScheduler()

    @BeforeEach
    fun setUp() = Dispatchers.setMain(dispatcher)

    @AfterEach
    fun tearDown() = Dispatchers.resetMain()

    private fun TestScope.viewModel(model: FakeTextEmbedder = embedder, query: String = ""): SearchViewModel {
        val index = NoteIndex(notes, chunks, model, { 600 }, dispatcher)
        return SearchViewModel(index, notes, model, scheduler, query = query).also { runCurrent() }
    }

    @Test
    fun `Search instead opens with the question in the field and searches it at once`() = runTest(dispatcher) {
        val vm = viewModel(query = "doctor")
        assertThat(vm.uiState.value.query).isEqualTo("doctor")
        // No 300 ms wait: runCurrent() in viewModel() has already searched.
        assertThat(vm.uiState.value.searched).isTrue()
        assertThat(vm.uiState.value.results.first().note.id).isEqualTo(1L)
    }

    @Test
    fun `opening Search catches the index up`() = runTest(dispatcher) {
        viewModel()
        assertThat(scheduler.runs).containsExactly(false)
    }

    @Test
    fun `it waits 300 ms after the last key`() = runTest(dispatcher) {
        val vm = viewModel()
        vm.onQuery("doc")
        advanceTimeBy(200)
        vm.onQuery("doctor")
        advanceTimeBy(299)
        assertThat(vm.uiState.value.searched).isFalse()
        assertThat(embedder.calls).isEqualTo(0)
        advanceTimeBy(2)
        advanceUntilIdle()
        assertThat(vm.uiState.value.searched).isTrue()
        assertThat(embedder.calls).isEqualTo(1)
    }

    @Test
    fun `a note with several chunks shows only its best one`() = runTest(dispatcher) {
        val vm = viewModel()
        vm.onMode(SearchMode.MEANING)
        vm.onQuery("doctor")
        advanceUntilIdle()
        val results = vm.uiState.value.results
        assertThat(results.map { it.note.id }).containsExactly(1L, 2L)
        assertThat(results.first().hit.text).isEqualTo("Dentist at 5 on Friday")
    }

    @Test
    fun `a chip searches at once with the new mode`() = runTest(dispatcher) {
        val vm = viewModel()
        vm.onQuery("milk")
        advanceUntilIdle()
        vm.onMode(SearchMode.WORDS)
        runCurrent()
        assertThat(vm.uiState.value.mode).isEqualTo(SearchMode.WORDS)
        assertThat(vm.uiState.value.results.map { it.note.id }).containsExactly(2L)
    }

    @Test
    fun `nothing close shows the empty state`() = runTest(dispatcher) {
        val vm = viewModel()
        vm.onMode(SearchMode.WORDS)
        vm.onQuery("passport")
        advanceUntilIdle()
        assertThat(vm.uiState.value.results).isEmpty()
        assertThat(vm.uiState.value.searched).isTrue()
    }

    @Test
    fun `a new search cancels the old one`() = runTest(dispatcher) {
        val gate = CompletableDeferred<Unit>()
        val slow = FakeTextEmbedder(mapOf("milk" to floatArrayOf(0f, 1f, 0f)), gate = gate)
        val vm = viewModel(slow)
        vm.onQuery("doctor")
        advanceTimeBy(301)
        runCurrent()
        assertThat(vm.uiState.value.searching).isTrue()
        vm.onQuery("milk")
        advanceTimeBy(301)
        gate.complete(Unit)
        advanceUntilIdle()
        assertThat(vm.uiState.value.query).isEqualTo("milk")
        assertThat(vm.uiState.value.results.first().note.id).isEqualTo(2L)
    }

    @Test
    fun `a blank query clears the results`() = runTest(dispatcher) {
        val vm = viewModel()
        vm.onQuery("milk")
        advanceUntilIdle()
        vm.onQuery("  ")
        advanceUntilIdle()
        assertThat(vm.uiState.value.results).isEmpty()
        assertThat(vm.uiState.value.searched).isFalse()
    }

    @Test
    fun `when indexing ends it searches again`() = runTest(dispatcher) {
        val vm = viewModel()
        vm.onQuery("milk")
        advanceUntilIdle()
        scheduler.isIndexing.value = true
        runCurrent()
        assertThat(vm.uiState.value.indexing).isTrue()
        val before = embedder.calls
        scheduler.isIndexing.value = false
        advanceUntilIdle()
        assertThat(vm.uiState.value.indexing).isFalse()
        assertThat(embedder.calls).isEqualTo(before + 1)
    }

    @Test
    fun `without the model it shows the card and never searches`() = runTest(dispatcher) {
        val missing = FakeTextEmbedder(available = false)
        val vm = viewModel(missing)
        assertThat(vm.uiState.value.noModel).isTrue()
        assertThat(scheduler.runs).isEmpty()
        vm.onQuery("milk")
        advanceUntilIdle()
        assertThat(missing.calls).isEqualTo(0)

        missing.available = true
        vm.checkModel()
        advanceUntilIdle()
        assertThat(vm.uiState.value.noModel).isFalse()
        assertThat(scheduler.runs).containsExactly(false)
    }

    @Test
    fun `an error shows and Retry searches again`() = runTest(dispatcher) {
        val broken = FakeTextEmbedder(error = IllegalStateException("load failed"))
        val vm = viewModel(broken)
        vm.onQuery("milk")
        advanceUntilIdle()
        assertThat(vm.uiState.value.error).isNotNull()
        broken.error = null
        vm.retry()
        advanceUntilIdle()
        assertThat(vm.uiState.value.error).isEqualTo(null)
        assertThat(vm.uiState.value.searched).isTrue()
    }
}

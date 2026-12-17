package com.isem.thirtyonedaysofandroidai.presentation.yaad

import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isNotNull
import assertk.assertions.isTrue
import com.isem.thirtyonedaysofandroidai.domain.FakeChunkSizeStore
import com.isem.thirtyonedaysofandroidai.domain.FakeChunkStore
import com.isem.thirtyonedaysofandroidai.domain.FakeIndexScheduler
import com.isem.thirtyonedaysofandroidai.domain.FakeMeaningNoteStore
import com.isem.thirtyonedaysofandroidai.domain.FakeProbeStore
import com.isem.thirtyonedaysofandroidai.domain.FakeTextEmbedder
import com.isem.thirtyonedaysofandroidai.domain.NoteIndex
import com.isem.thirtyonedaysofandroidai.domain.SearchMode
import com.isem.thirtyonedaysofandroidai.domain.SearchProbe
import com.isem.thirtyonedaysofandroidai.domain.chunk
import com.isem.thirtyonedaysofandroidai.domain.plainNote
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
class SearchTestViewModelTest {

    private val main = UnconfinedTestDispatcher()
    private val notes = FakeMeaningNoteStore(
        listOf(plainNote(1, "Dentist", "Dentist at 5 on Friday"), plainNote(2, "Groceries", "Buy milk and eggs"))
    )
    private val chunks = FakeChunkStore().apply {
        chunks.value = listOf(chunk(1, "Dentist at 5 on Friday", 1f, 0f, 0f), chunk(2, "Buy milk and eggs", 0f, 1f, 0f))
    }
    private val embedder = FakeTextEmbedder(
        mapOf("When is the doctor?" to floatArrayOf(1f, 0f, 0f), "What food do I need?" to floatArrayOf(0f, 1f, 0f))
    )
    private val probes = FakeProbeStore(
        listOf(SearchProbe(1, "When is the doctor?", 1), SearchProbe(2, "What food do I need?", 2))
    )
    private val sizes = FakeChunkSizeStore()
    private val scheduler = FakeIndexScheduler()
    private val logs = mutableListOf<String>()
    private var clock = 0L

    @BeforeEach
    fun setUp() = Dispatchers.setMain(main)

    @AfterEach
    fun tearDown() = Dispatchers.resetMain()

    private fun viewModel(model: FakeTextEmbedder = embedder, logText: Boolean = true) = SearchTestViewModel(
        index = NoteIndex(notes, chunks, model, { 600 }, main),
        notes = notes, probes = probes, chunks = chunks, chunkSizes = sizes, embedder = model,
        scheduler = scheduler, now = { clock.also { clock += 5 } }, log = { logs += it }, logText = logText,
    )

    @Test
    fun `starts with the questions, the notes and the index size`() {
        val state = viewModel().uiState.value
        assertThat(state.probes.size).isEqualTo(2)
        assertThat(state.notes.size).isEqualTo(2)
        assertThat(state.chunks).isEqualTo(2)
        assertThat(state.chunkSize).isEqualTo(600)
        assertThat(state.canRun).isTrue()
    }

    @Test
    fun `a question needs text and a note`() {
        val vm = viewModel()
        vm.onQuestion("Where is the receipt?")
        assertThat(vm.uiState.value.canAdd).isFalse()
        vm.pickNote(2)
        assertThat(vm.uiState.value.canAdd).isTrue()
        vm.add()
        assertThat(probes.probes.value.last()).isEqualTo(SearchProbe(3, "Where is the receipt?", 2))
        assertThat(vm.uiState.value.question).isEqualTo("")
        assertThat(vm.uiState.value.pickedNote).isEqualTo(null)
    }

    @Test
    fun `a blank question or an unknown note is not added`() {
        val vm = viewModel()
        vm.onQuestion("   ")
        vm.pickNote(1)
        vm.add()
        vm.onQuestion("Real question")
        vm.pickNote(99)
        vm.add()
        assertThat(probes.probes.value.size).isEqualTo(2)
    }

    @Test
    fun `delete removes a question`() {
        val vm = viewModel()
        vm.delete(1)
        assertThat(vm.uiState.value.probes.map { it.id }).containsExactly(2L)
    }

    @Test
    fun `Run fills Words, Meaning and Both with recall, time and failures`() {
        val vm = viewModel()
        vm.run()
        val runs = vm.uiState.value.runs
        assertThat(runs.map { it.mode }).containsExactly(SearchMode.WORDS, SearchMode.MEANING, SearchMode.BOTH)
        // No question shares a word with its note, so words finds nothing and meaning finds both.
        assertThat(runs[0].recall).isEqualTo(0f)
        assertThat(runs[0].failed.size).isEqualTo(2)
        assertThat(runs[1].recall).isEqualTo(1f)
        assertThat(runs[2].recall).isEqualTo(1f)
        assertThat(runs[1].msPerSearch).isEqualTo(5L)
        assertThat(vm.uiState.value.runChunkSize).isEqualTo(600)
        assertThat(vm.uiState.value.running).isFalse()
        assertThat(vm.uiState.value.done).isEqualTo(6)
        assertThat(logs.any { it.startsWith("meaning:") && "Recall@5 1.0 (2 of 2)" in it }).isTrue()
    }

    @Test
    fun `release logs keep numbers and drop the questions`() {
        viewModel(logText = false).run()
        assertThat(logs.none { "doctor" in it }).isTrue()
        viewModel(logText = true).run()
        assertThat(logs.any { "doctor" in it }).isTrue()
    }

    @Test
    fun `Run is ignored while running and while indexing`() {
        val gate = CompletableDeferred<Unit>()
        val slow = FakeTextEmbedder(gate = gate)
        val vm = viewModel(slow)
        vm.run()
        assertThat(vm.uiState.value.running).isTrue()
        vm.run()
        gate.complete(Unit)
        assertThat(slow.calls).isEqualTo(6)

        scheduler.isIndexing.value = true
        val done = vm.uiState.value.runs
        vm.run()
        assertThat(vm.uiState.value.runs).isEqualTo(done)
        assertThat(vm.uiState.value.canRun).isFalse()
    }

    @Test
    fun `no questions means no run`() {
        probes.probes.value = emptyList()
        val vm = viewModel()
        vm.run()
        assertThat(vm.uiState.value.runs).isEmpty()
    }

    @Test
    fun `a new chunk size is saved and the index rebuilt`() {
        val vm = viewModel()
        vm.setChunkSize(200)
        assertThat(sizes.size.value).isEqualTo(200)
        assertThat(vm.uiState.value.chunkSize).isEqualTo(200)
        assertThat(scheduler.runs).containsExactly(true)
        vm.setChunkSize(200)
        vm.setChunkSize(333)
        assertThat(scheduler.runs).containsExactly(true)
        vm.rebuild()
        assertThat(scheduler.runs).containsExactly(true, true)
    }

    @Test
    fun `an error during the run shows and keeps the old results`() {
        val broken = FakeTextEmbedder(error = IllegalStateException("load failed"))
        val vm = viewModel(broken)
        vm.run()
        assertThat(vm.uiState.value.error).isNotNull()
        assertThat(vm.uiState.value.running).isFalse()
        assertThat(vm.uiState.value.runs).isEmpty()
    }

    @Test
    fun `without the model nothing runs or rebuilds`() {
        val vm = viewModel(FakeTextEmbedder(available = false))
        assertThat(vm.uiState.value.noModel).isTrue()
        assertThat(vm.uiState.value.canRun).isFalse()
        vm.rebuild()
        assertThat(scheduler.runs).isEmpty()
    }
}

package com.isem.thirtyonedaysofandroidai.presentation.yaad

import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEqualTo
import assertk.assertions.isInstanceOf
import assertk.assertions.isNull
import assertk.assertions.isTrue
import com.isem.thirtyonedaysofandroidai.domain.FakeLimitStore
import com.isem.thirtyonedaysofandroidai.domain.FakeMeaningNoteStore
import com.isem.thirtyonedaysofandroidai.domain.FakeTextEmbedder
import com.isem.thirtyonedaysofandroidai.domain.DEFAULT_LIMIT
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
import kotlin.math.cos
import kotlin.math.sin

@OptIn(ExperimentalCoroutinesApi::class)
class NoteViewModelTest {

    @BeforeEach
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterEach
    fun tearDown() = Dispatchers.resetMain()

    private val dentist = plainNote(1, "Dentist", "Friday at 5")
    private val doctor = plainNote(2, "Doctor", "this week")
    private val clinic = plainNote(3, "Clinic", "Monday")
    private val crash = plainNote(4, "Login crash", "fix")

    /** A unit vector at [degrees] from the target's: its score is cos(degrees). */
    private fun at(degrees: Double) = Math.toRadians(degrees).let { floatArrayOf(cos(it).toFloat(), sin(it).toFloat()) }

    private val vectors = mapOf(
        "Dentist. Friday at 5" to at(0.0),
        "Doctor. this week" to at(20.0), // 0.94
        "Clinic. Monday" to at(30.0), // 0.87
        "Login crash. fix" to at(80.0), // 0.17, under the limit
    )
    private val store = FakeMeaningNoteStore(listOf(dentist, doctor, clinic, crash))

    @Test
    fun `shows the note and the similar ones at or above the limit, highest first`() {
        val vm = NoteViewModel(1, store, FakeTextEmbedder(vectors), FakeLimitStore())

        val state = vm.uiState.value
        assertThat(state.note).isEqualTo(dentist)
        val done = state.similar as SimilarState.Done
        assertThat(done.notes.map { it.first.id }).containsExactly(2L, 3L)
        assertThat(done.notes.all { it.second >= DEFAULT_LIMIT }).isTrue()
        assertThat(done.hidden).isEqualTo(1)
    }

    @Test
    fun `nothing above the limit is an empty list with every closest note counted as hidden`() {
        val vm = NoteViewModel(4, store, FakeTextEmbedder(vectors.mapValues { at(85.0) } + ("Login crash. fix" to at(0.0))), FakeLimitStore())

        val done = vm.uiState.value.similar as SimilarState.Done
        assertThat(done.notes).isEqualTo(emptyList())
        assertThat(done.hidden).isEqualTo(3)
    }

    @Test
    fun `a missing model file shows the adb card, and Check again finds it once pushed`() {
        val embedder = FakeTextEmbedder(vectors, available = false)
        val vm = NoteViewModel(1, store, embedder, FakeLimitStore())
        assertThat(vm.uiState.value.similar).isEqualTo(SimilarState.NoModel)
        assertThat(embedder.calls).isEqualTo(0)

        embedder.available = true
        vm.refresh()

        assertThat(vm.uiState.value.similar).isInstanceOf<SimilarState.Done>()
    }

    @Test
    fun `the first load says the model is loading, a loaded model only that it compares`() {
        val gate = CompletableDeferred<Unit>()
        val embedder = FakeTextEmbedder(vectors, gate = gate)
        val vm = NoteViewModel(1, store, embedder, FakeLimitStore())
        assertThat(vm.uiState.value.similar).isEqualTo(SimilarState.Working(loadingModel = true))

        gate.complete(Unit)
        assertThat(vm.uiState.value.similar).isInstanceOf<SimilarState.Done>()

        embedder.gate = CompletableDeferred()
        vm.refresh()
        assertThat(vm.uiState.value.similar).isEqualTo(SimilarState.Working(loadingModel = false))
    }

    @Test
    fun `refresh while comparing is ignored`() {
        val gate = CompletableDeferred<Unit>()
        val embedder = FakeTextEmbedder(vectors, gate = gate)
        val vm = NoteViewModel(1, store, embedder, FakeLimitStore())
        val callsBefore = embedder.calls

        vm.refresh()
        assertThat(embedder.calls).isEqualTo(callsBefore)
        gate.complete(Unit)
    }

    @Test
    fun `an embedder error becomes Failed, and refresh tries again`() {
        val embedder = FakeTextEmbedder(vectors, error = IllegalStateException("Failed to initialize the engine"))
        val vm = NoteViewModel(1, store, embedder, FakeLimitStore())
        assertThat(vm.uiState.value.similar).isEqualTo(SimilarState.Failed("Failed to initialize the engine"))

        embedder.error = null
        vm.refresh()
        assertThat(vm.uiState.value.similar).isInstanceOf<SimilarState.Done>()
    }

    @Test
    fun `a note that is gone says so and never loads the model`() {
        val embedder = FakeTextEmbedder(vectors)
        val vm = NoteViewModel(99, store, embedder, FakeLimitStore())

        assertThat(vm.uiState.value.gone).isTrue()
        assertThat(vm.uiState.value.note).isNull()
        assertThat(embedder.calls).isEqualTo(0)
    }

    @Test
    fun `a note alone has nothing similar`() {
        val vm = NoteViewModel(1, FakeMeaningNoteStore(listOf(dentist)), FakeTextEmbedder(vectors), FakeLimitStore())
        assertThat(vm.uiState.value.similar).isEqualTo(SimilarState.Done(emptyList(), hidden = 0))
    }

    @Test
    fun `the limit set in the Meaning lab decides what is hidden`() {
        val vm = NoteViewModel(1, store, FakeTextEmbedder(vectors), FakeLimitStore(0.1f))

        val done = vm.uiState.value.similar as SimilarState.Done
        assertThat(done.notes.map { it.first.id }).containsExactly(2L, 3L, 4L)
        assertThat(done.hidden).isEqualTo(0)
        assertThat(vm.uiState.value.limit).isEqualTo(0.1f)
    }

    @Test
    fun `the log lists every closest note with its score`() {
        val lines = mutableListOf<String>()
        NoteViewModel(1, store, FakeTextEmbedder(vectors), FakeLimitStore(), log = { lines += it })
        assertThat(lines).containsExactly("Similar to #1: #2 0.94, #3 0.87, #4 0.17")
    }
}

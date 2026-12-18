package com.isem.thirtyonedaysofandroidai.presentation.yaad

import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.hasSize
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isInstanceOf
import assertk.assertions.isNotNull
import assertk.assertions.isTrue
import assertk.assertions.prop
import assertk.assertions.single
import com.isem.thirtyonedaysofandroidai.domain.AiError
import com.isem.thirtyonedaysofandroidai.domain.AiException
import com.isem.thirtyonedaysofandroidai.domain.AskStage
import com.isem.thirtyonedaysofandroidai.domain.FakeChunkStore
import com.isem.thirtyonedaysofandroidai.domain.FakeConnectivity
import com.isem.thirtyonedaysofandroidai.domain.FakeIndexScheduler
import com.isem.thirtyonedaysofandroidai.domain.FakeMeaningNoteStore
import com.isem.thirtyonedaysofandroidai.domain.FakeNotesModel
import com.isem.thirtyonedaysofandroidai.domain.FakeTextEmbedder
import com.isem.thirtyonedaysofandroidai.domain.NoteIndex
import com.isem.thirtyonedaysofandroidai.domain.NotFound
import com.isem.thirtyonedaysofandroidai.domain.NotesAnswer
import com.isem.thirtyonedaysofandroidai.domain.NotesAsker
import com.isem.thirtyonedaysofandroidai.domain.RawAnswer
import com.isem.thirtyonedaysofandroidai.domain.RawCitation
import com.isem.thirtyonedaysofandroidai.domain.chunk
import com.isem.thirtyonedaysofandroidai.domain.plainNote
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AskViewModelTest {

    private val dispatcher = StandardTestDispatcher()
    private val notes = FakeMeaningNoteStore(
        listOf(plainNote(1, "Dentist", "Dentist at 5 on Friday"), plainNote(2, "Groceries", "Buy milk and eggs"))
    )
    private val chunks = FakeChunkStore().apply {
        chunks.value = listOf(
            chunk(1, "Dentist at 5 on Friday", 1f, 0f, 0f),
            chunk(1, "Bring the X-ray to the dentist", 0.95f, 0.05f, 0f),
            chunk(2, "Buy milk and eggs", 0f, 1f, 0f),
        )
    }
    private val embedder = FakeTextEmbedder(mapOf("when is the doctor" to floatArrayOf(1f, 0f, 0f)))
    private val scheduler = FakeIndexScheduler()
    private val connectivity = FakeConnectivity()
    private val model = FakeNotesModel(RawAnswer(true, "Friday at 5.", listOf(RawCitation(1, "at 5 on Friday"))))

    @BeforeEach
    fun setUp() = Dispatchers.setMain(dispatcher)

    @AfterEach
    fun tearDown() = Dispatchers.resetMain()

    private fun TestScope.viewModel(model: FakeTextEmbedder = embedder): AskViewModel {
        val index = NoteIndex(notes, chunks, model, { 600 }, dispatcher)
        val asker = NotesAsker(index, notes, this@AskViewModelTest.model, connectivity)
        return AskViewModel(asker, model, scheduler).also { runCurrent() }
    }

    private fun AskViewModel.ask(question: String) {
        onDraft(question)
        send()
    }

    @Test
    fun `a grounded answer joins the list with the number of pieces sent`() = runTest {
        val vm = viewModel()
        vm.ask("when is the doctor")
        advanceUntilIdle()
        val state = vm.uiState.value
        assertThat(state.draft).isEqualTo("")
        assertThat(state.status).isEqualTo(AskStatus.Idle)
        val turn = state.turns.single()
        assertThat(turn.question).isEqualTo("when is the doctor")
        assertThat(turn.answer).isInstanceOf<NotesAnswer.Grounded>()
        assertThat(turn.sent).isEqualTo(2) // two chunks, one note
    }

    @Test
    fun `while working the screen sees the real stage`() = runTest {
        model.gate = CompletableDeferred()
        val vm = viewModel()
        vm.ask("when is the doctor")
        runCurrent()
        val working = vm.uiState.value.status
        assertThat(working).isInstanceOf<AskStatus.Working>().prop(AskStatus.Working::question).isEqualTo("when is the doctor")
        val stage = (working as AskStatus.Working).stage
        assertThat(stage).isNotNull().isInstanceOf<AskStage.Reading>().prop(AskStage.Reading::notes).isEqualTo(1)
        assertThat(vm.uiState.value.canSend).isFalse()
        model.gate?.complete(Unit)
        advanceUntilIdle()
        assertThat(vm.uiState.value.turns).hasSize(1)
    }

    @Test
    fun `nothing close is answered without Gemini and sends nothing`() = runTest {
        val vm = viewModel()
        vm.ask("passport")
        advanceUntilIdle()
        val turn = vm.uiState.value.turns.single()
        assertThat(turn.answer).isEqualTo(NotesAnswer.NotInNotes(NotFound.NO_CLOSE_NOTE))
        assertThat(turn.sent).isEqualTo(0)
        assertThat(model.prompts).isEmpty()
    }

    @Test
    fun `offline keeps the question in the field and Try again sends it`() = runTest {
        connectivity.online = false
        val vm = viewModel()
        vm.ask("when is the doctor")
        advanceUntilIdle()
        assertThat(vm.uiState.value.draft).isEqualTo("when is the doctor")
        assertThat(vm.uiState.value.status).isEqualTo(AskStatus.Failed(AiError.OFFLINE))
        assertThat(vm.uiState.value.turns).isEmpty()

        connectivity.online = true
        vm.retry()
        advanceUntilIdle()
        assertThat(vm.uiState.value.status).isEqualTo(AskStatus.Idle)
        assertThat(vm.uiState.value.turns).single().prop(AskTurn::question).isEqualTo("when is the doctor")
    }

    @Test
    fun `a failure keeps what was typed meanwhile`() = runTest {
        model.gate = CompletableDeferred()
        model.failures += AiException(AiError.BLOCKED)
        val vm = viewModel()
        vm.ask("when is the doctor")
        runCurrent()
        vm.onDraft("something new")
        model.gate?.complete(Unit)
        advanceUntilIdle()
        assertThat(vm.uiState.value.draft).isEqualTo("something new")
        assertThat(vm.uiState.value.status).isEqualTo(AskStatus.Failed(AiError.BLOCKED))
    }

    @Test
    fun `a second send while working is ignored`() = runTest {
        model.gate = CompletableDeferred()
        val vm = viewModel()
        vm.ask("when is the doctor")
        runCurrent()
        vm.ask("when is the doctor")
        model.gate?.complete(Unit)
        advanceUntilIdle()
        assertThat(vm.uiState.value.turns).hasSize(1)
        assertThat(model.prompts).hasSize(1)
    }

    @Test
    fun `an example chip asks at once`() = runTest {
        val vm = viewModel()
        vm.askExample("when is the doctor")
        advanceUntilIdle()
        assertThat(vm.uiState.value.turns.map { it.question }).containsExactly("when is the doctor")
    }

    @Test
    fun `a blank question is not sent`() = runTest {
        val vm = viewModel()
        vm.ask("   ")
        advanceUntilIdle()
        assertThat(vm.uiState.value.turns).isEmpty()
    }

    @Test
    fun `without the embedding model nothing can be sent until it arrives`() = runTest {
        val missing = FakeTextEmbedder(available = false)
        val vm = viewModel(missing)
        assertThat(vm.uiState.value.noModel).isTrue()
        assertThat(scheduler.runs).isEmpty()
        vm.onDraft("when is the doctor")
        assertThat(vm.uiState.value.canSend).isFalse()

        missing.available = true
        vm.checkModel()
        assertThat(vm.uiState.value.noModel).isFalse()
        assertThat(scheduler.runs).containsExactly(false)
        assertThat(vm.uiState.value.canSend).isTrue()
    }

    @Test
    fun `opening Ask catches the index up`() = runTest {
        viewModel()
        assertThat(scheduler.runs).containsExactly(false)
    }
}

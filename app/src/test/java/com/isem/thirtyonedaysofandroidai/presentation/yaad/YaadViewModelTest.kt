package com.isem.thirtyonedaysofandroidai.presentation.yaad

import androidx.lifecycle.SavedStateHandle
import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isInstanceOf
import assertk.assertions.isNull
import assertk.assertions.isTrue
import com.isem.thirtyonedaysofandroidai.domain.AiError
import com.isem.thirtyonedaysofandroidai.domain.AiException
import com.isem.thirtyonedaysofandroidai.domain.FakeConnectivity
import com.isem.thirtyonedaysofandroidai.domain.FakeIndexScheduler
import com.isem.thirtyonedaysofandroidai.domain.Note
import com.isem.thirtyonedaysofandroidai.domain.NoteKind
import com.isem.thirtyonedaysofandroidai.domain.NoteStore
import com.isem.thirtyonedaysofandroidai.domain.PhotoReader
import com.isem.thirtyonedaysofandroidai.domain.PhotoResult
import com.isem.thirtyonedaysofandroidai.domain.SizeResult
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import java.time.LocalDate
import kotlin.random.Random

private class FakeNoteStore : NoteStore {
    val notes = MutableStateFlow<List<Note>>(emptyList())
    override fun all(): Flow<List<Note>> = notes
    override suspend fun insert(note: Note): Long {
        val id = notes.value.size + 1L
        notes.value = listOf(note.copy(id = id)) + notes.value
        return id
    }
    override suspend fun byId(id: Long) = notes.value.firstOrNull { it.id == id }
}

private class FakePhotoReader : PhotoReader {
    val results = ArrayDeque<Result<PhotoResult>>()
    val reads = mutableListOf<Pair<String, LocalDate>>()
    val deleted = mutableListOf<String>()
    var gate: CompletableDeferred<Unit>? = null
    var sizes: Result<List<SizeResult>> = Result.success(emptyList())
    var sizeCalls = 0
    var sizeGate: CompletableDeferred<Unit>? = null

    override suspend fun read(uri: String, today: LocalDate): PhotoResult {
        reads += uri to today
        gate?.await()
        return results.removeFirst().getOrThrow()
    }
    override suspend fun delete(photoPath: String) { deleted += photoPath }
    override suspend fun compareSizes(uri: String, today: LocalDate, sides: List<Int>): List<SizeResult> {
        sizeCalls++
        sizeGate?.await()
        return sizes.getOrThrow()
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class YaadViewModelTest {

    private val store = FakeNoteStore()
    private val reader = FakePhotoReader()
    private val network = FakeConnectivity()
    private val scheduler = FakeIndexScheduler()
    private val main = UnconfinedTestDispatcher()
    private val today = LocalDate.of(2026, 12, 15)
    private lateinit var savedState: SavedStateHandle
    private lateinit var viewModel: YaadViewModel

    private val state get() = viewModel.uiState.value
    private val review get() = state.step as YaadStep.Review

    private val bill = Note(
        kind = NoteKind.BILL, title = "Electricity bill", text = "Amount due 84.20", date = "2026-12-28",
        amount = 84.2, todos = "Pay the bill", photoPath = "/files/photos/1.jpg",
    )

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(main)
        savedState = SavedStateHandle()
        viewModel = newViewModel()
    }

    @AfterEach
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun newViewModel() = YaadViewModel(store, reader, network, { today }, savedState, Random(1), scheduler = scheduler)

    private fun readBill(unsure: List<String> = listOf("84.20")) {
        reader.results.add(Result.success(PhotoResult.Read(bill, unsure)))
        viewModel.read("content://picked/1", PhotoSource.GALLERY)
    }

    @Test
    fun `starts idle with the notes from the store`() {
        assertThat(state.step).isEqualTo(YaadStep.Idle)
        assertThat(state.notes).isEmpty()
    }

    @Test
    fun `a read photo opens Review with the draft and the unsure words`() {
        readBill()
        assertThat(review.draft).isEqualTo(
            ReviewDraft(NoteKind.BILL, "Electricity bill", "2026-12-28", "84.2", "Pay the bill", "Amount due 84.20", "/files/photos/1.jpg", "content://picked/1")
        )
        assertThat(review.unsure).containsExactly("84.20")
        assertThat(reader.reads).containsExactly("content://picked/1" to today)
        assertThat(state.lastSource).isEqualTo(PhotoSource.GALLERY)
    }

    @Test
    fun `Reading shows while the photo is read`() {
        reader.gate = CompletableDeferred()
        reader.results.add(Result.success(PhotoResult.Unreadable))
        viewModel.read("content://x", PhotoSource.CAMERA)
        assertThat(state.step).isEqualTo(YaadStep.Reading)
        reader.gate!!.complete(Unit)
        assertThat(state.step).isEqualTo(YaadStep.Unreadable)
    }

    @Test
    fun `a second photo while one is read is ignored`() {
        reader.gate = CompletableDeferred()
        reader.results.add(Result.success(PhotoResult.Unreadable))
        viewModel.read("content://a", PhotoSource.CAMERA)
        viewModel.read("content://b", PhotoSource.CAMERA)
        assertThat(reader.reads.map { it.first }).containsExactly("content://a")
    }

    @Test
    fun `an unreadable photo shows Unreadable`() {
        reader.results.add(Result.success(PhotoResult.Unreadable))
        viewModel.read("content://x", PhotoSource.CAMERA)
        assertThat(state.step).isEqualTo(YaadStep.Unreadable)
    }

    @Test
    fun `offline fails at once without calling the model`() {
        network.online = false
        viewModel.read("content://x", PhotoSource.CAMERA)
        assertThat(state.step).isEqualTo(YaadStep.Error(AiError.OFFLINE))
        assertThat(reader.reads).isEmpty()
    }

    @Test
    fun `a permanent error shows its reason, and Retry reads the same photo again`() {
        reader.results.add(Result.failure(AiException(AiError.BLOCKED)))
        viewModel.read("content://x", PhotoSource.CAMERA)
        assertThat(state.step).isEqualTo(YaadStep.Error(AiError.BLOCKED))

        reader.results.add(Result.success(PhotoResult.Read(bill, emptyList())))
        viewModel.retry()
        assertThat(state.step).isInstanceOf(YaadStep.Review::class)
        assertThat(reader.reads.map { it.first }).containsExactly("content://x", "content://x")
    }

    @Test
    fun `a busy server is tried again by itself`() {
        reader.results.add(Result.failure(AiException(AiError.SERVER_BUSY)))
        reader.results.add(Result.success(PhotoResult.Read(bill, emptyList())))
        viewModel.read("content://x", PhotoSource.CAMERA)
        assertThat(state.retrying).isEqualTo(AiError.SERVER_BUSY)

        main.scheduler.advanceUntilIdle()
        assertThat(state.step).isInstanceOf(YaadStep.Review::class)
        assertThat(state.retrying).isNull()
    }

    @Test
    fun `Save stores the edited note and goes back to the list`() {
        readBill()
        viewModel.edit { it.copy(title = "December bill", amount = "90,50", date = null, todos = "Pay\n\n Call ") }
        viewModel.save()

        assertThat(state.step).isEqualTo(YaadStep.Idle)
        val saved = state.notes.single()
        assertThat(saved.title).isEqualTo("December bill")
        assertThat(saved.amount).isEqualTo(90.5)
        assertThat(saved.date).isNull()
        assertThat(saved.todos).isEqualTo("Pay\nCall")
        assertThat(saved.photoPath).isEqualTo("/files/photos/1.jpg")
        assertThat(reader.deleted).isEmpty()
    }

    @Test
    fun `an amount that is not a number keeps Review open`() {
        readBill()
        viewModel.edit { it.copy(amount = "12,5x") }
        assertThat(review.draft.amountValid).isFalse()
        viewModel.save()
        assertThat(state.step).isInstanceOf(YaadStep.Review::class)
        assertThat(state.notes).isEmpty()
    }

    @Test
    fun `an empty amount is fine and saves as none`() {
        readBill()
        viewModel.edit { it.copy(amount = " ") }
        assertThat(review.draft.amountValid).isTrue()
        viewModel.save()
        assertThat(state.notes.single().amount).isNull()
    }

    @Test
    fun `Discard drops the note and deletes the photo copy`() {
        readBill()
        viewModel.discard()
        assertThat(state.step).isEqualTo(YaadStep.Idle)
        assertThat(state.notes).isEmpty()
        assertThat(reader.deleted).containsExactly("/files/photos/1.jpg")
    }

    @Test
    fun `Discard on Unreadable has no photo to delete`() {
        reader.results.add(Result.success(PhotoResult.Unreadable))
        viewModel.read("content://x", PhotoSource.CAMERA)
        viewModel.discard()
        assertThat(state.step).isEqualTo(YaadStep.Idle)
        assertThat(reader.deleted).isEmpty()
    }

    @Test
    fun `the edited review comes back after the app was killed`() {
        readBill(unsure = listOf("84.20", "Energy Co."))
        viewModel.edit { it.copy(title = "Edited", kind = NoteKind.OTHER) }

        viewModel = newViewModel()

        assertThat(review.draft.title).isEqualTo("Edited")
        assertThat(review.draft.kind).isEqualTo(NoteKind.OTHER)
        assertThat(review.draft.sourceUri).isEqualTo("content://picked/1")
        assertThat(review.unsure).containsExactly("84.20", "Energy Co.")
        assertThat(state.lastSource).isEqualTo(PhotoSource.GALLERY)
    }

    @Test
    fun `Unreadable and errors come back after the app was killed, Idle stays Idle`() {
        reader.results.add(Result.success(PhotoResult.Unreadable))
        viewModel.read("content://x", PhotoSource.CAMERA)
        assertThat(newViewModel().uiState.value.step).isEqualTo(YaadStep.Unreadable)

        network.online = false
        viewModel.retry()
        assertThat(newViewModel().uiState.value.step).isEqualTo(YaadStep.Error(AiError.OFFLINE))

        network.online = true
        viewModel.discard()
        assertThat(newViewModel().uiState.value.step).isEqualTo(YaadStep.Idle)
    }

    @Test
    fun `a read cut off by the app being killed starts again`() {
        // The first read never finishes: the app was killed while it waited for the model.
        reader.gate = CompletableDeferred()
        viewModel.read("content://x", PhotoSource.CAMERA)
        assertThat(state.step).isEqualTo(YaadStep.Reading)

        reader.gate = null
        reader.results.add(Result.success(PhotoResult.Read(bill, emptyList())))
        viewModel = newViewModel()
        assertThat(state.step).isInstanceOf(YaadStep.Review::class)
        assertThat(reader.reads.map { it.first }).containsExactly("content://x", "content://x")
    }

    @Test
    fun `compare sizes runs on the photo under review`() {
        readBill()
        val rows = listOf(SizeResult(384, 30, 258, 1_100, PhotoResult.Unreadable))
        reader.sizes = Result.success(rows)
        viewModel.compareSizes()
        assertThat(state.sizes).isEqualTo(SizeTest(rows = rows))
    }

    @Test
    fun `compare sizes offline or failing shows the reason`() {
        readBill()
        network.online = false
        viewModel.compareSizes()
        assertThat(state.sizes.error).isEqualTo(AiError.OFFLINE)
        assertThat(reader.sizeCalls).isEqualTo(0)

        network.online = true
        reader.sizes = Result.failure(AiException(AiError.QUOTA))
        viewModel.compareSizes()
        assertThat(state.sizes.error).isEqualTo(AiError.QUOTA)
    }

    @Test
    fun `compare sizes does nothing outside Review`() {
        viewModel.compareSizes()
        assertThat(reader.sizeCalls).isEqualTo(0)
    }

    @Test
    fun `edits outside Review are ignored`() {
        viewModel.edit { it.copy(title = "x") }
        viewModel.save()
        assertThat(state.step).isEqualTo(YaadStep.Idle)
        assertThat(state.notes).isEmpty()
    }

    @Test
    fun `a new photo clears the last size test`() {
        readBill()
        reader.sizes = Result.success(listOf(SizeResult(384, 30, 258, 1_100, null)))
        viewModel.compareSizes()
        viewModel.discard()
        readBill()
        assertThat(state.sizes).isEqualTo(SizeTest())
    }

    @Test
    fun `Save stops a running size test, so the next photo gets its own`() {
        readBill()
        val gate = CompletableDeferred<Unit>()
        reader.sizeGate = gate
        viewModel.compareSizes()
        assertThat(state.sizes.running).isTrue()

        viewModel.save()
        assertThat(state.sizes).isEqualTo(SizeTest())

        gate.complete(Unit)
        readBill()
        assertThat(state.sizes).isEqualTo(SizeTest())
        reader.sizeGate = null
        reader.sizes = Result.success(listOf(SizeResult(1024, 40, 1100, 2_000, null)))
        viewModel.compareSizes()
        assertThat(state.sizes.rows.single().maxSide).isEqualTo(1024)
    }

    @Test
    fun `formatAmount drops a trailing zero`() {
        assertThat(formatAmount(42.0)).isEqualTo("42")
        assertThat(formatAmount(12.5)).isEqualTo("12.5")
    }

    // --- Typed notes and the search index ---

    @Test
    fun `a saved note goes into the search index`() {
        readBill()
        viewModel.save()
        assertThat(store.notes.value.size).isEqualTo(1)
        assertThat(scheduler.runs).containsExactly(false)
    }

    @Test
    fun `Type a note opens an empty Review with no photo and no Gemini call`() {
        network.online = false
        viewModel.typeNote()
        assertThat(review.draft).isEqualTo(ReviewDraft.typed())
        assertThat(review.draft.typed).isTrue()
        assertThat(review.unsure).isEmpty()
        assertThat(reader.reads).isEmpty()
    }

    @Test
    fun `an empty typed note can't be saved, a typed one is saved and indexed offline`() {
        network.online = false
        viewModel.typeNote()
        assertThat(review.draft.canSave).isFalse()
        viewModel.save()
        assertThat(store.notes.value).isEmpty()

        viewModel.edit { it.copy(title = "Passport", text = "Renew the passport before March") }
        viewModel.save()
        assertThat(state.step).isEqualTo(YaadStep.Idle)
        assertThat(store.notes.value.single().title).isEqualTo("Passport")
        assertThat(store.notes.value.single().photoPath).isNull()
        assertThat(scheduler.runs).containsExactly(false)
    }

    @Test
    fun `Type a note is ignored while a photo is read or reviewed`() {
        reader.gate = CompletableDeferred()
        reader.results.add(Result.success(PhotoResult.Read(bill, emptyList())))
        viewModel.read("content://picked/1", PhotoSource.GALLERY)
        viewModel.typeNote()
        assertThat(state.step).isEqualTo(YaadStep.Reading)
        reader.gate?.complete(Unit)
        viewModel.typeNote()
        assertThat(review.draft.title).isEqualTo("Electricity bill")
    }

    @Test
    fun `a typed draft survives the system killing the app`() {
        viewModel.typeNote()
        viewModel.edit { it.copy(title = "Passport") }
        val restored = newViewModel().uiState.value.step as YaadStep.Review
        assertThat(restored.draft.title).isEqualTo("Passport")
        assertThat(restored.draft.typed).isTrue()
    }
}

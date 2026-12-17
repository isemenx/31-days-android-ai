package com.isem.thirtyonedaysofandroidai.presentation.yaad

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.isem.thirtyonedaysofandroidai.domain.AiError
import com.isem.thirtyonedaysofandroidai.domain.Connectivity
import com.isem.thirtyonedaysofandroidai.domain.IndexScheduler
import com.isem.thirtyonedaysofandroidai.domain.NoteKind
import com.isem.thirtyonedaysofandroidai.domain.NoteStore
import com.isem.thirtyonedaysofandroidai.domain.PhotoReader
import com.isem.thirtyonedaysofandroidai.domain.PhotoResult
import com.isem.thirtyonedaysofandroidai.domain.aiError
import com.isem.thirtyonedaysofandroidai.domain.withRetry
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import kotlin.random.Random

/**
 * Day 15: Snap → Reading → Review (or Unreadable / Error) → Save or Discard. The step and the draft are
 * kept in [savedState], so a rotation or the system killing the app while the camera is open keeps them.
 */
class YaadViewModel(
    private val store: NoteStore,
    private val reader: PhotoReader,
    private val connectivity: Connectivity,
    private val today: () -> LocalDate,
    private val savedState: SavedStateHandle,
    private val random: Random = Random.Default,
    private val log: (String) -> Unit = {},
    private val releaseModel: suspend () -> Unit = {},
    /** Puts each saved note into the search index in the background; null where search isn't wired. */
    private val scheduler: IndexScheduler? = null,
) : ViewModel() {

    private val _uiState = MutableStateFlow(YaadUiState())
    val uiState: StateFlow<YaadUiState> = _uiState.asStateFlow()

    private var readJob: Job? = null
    private var sizeJob: Job? = null

    init {
        viewModelScope.launch { store.all().collect { notes -> _uiState.update { it.copy(notes = notes) } } }
        restore()
    }

    /**
     * Day 16: lets the embedding model go when Yaad goes to the background or the tab is left. The
     * next Similar notes or Compare loads it again.
     */
    fun onBackground() {
        viewModelScope.launch { releaseModel() }
    }

    /** Reads a picked or taken photo. Ignored while another one is being read. */
    fun read(uri: String, source: PhotoSource) {
        if (readJob?.isActive == true) return
        sizeJob?.cancel()
        savedState[KEY_URI] = uri
        savedState[KEY_SOURCE] = source.name
        _uiState.update { it.copy(lastSource = source, sizes = SizeTest()) }
        start(uri)
    }

    /** Opens an empty Review with no photo for a typed note. Works offline: Gemini isn't asked. */
    fun typeNote() {
        val step = _uiState.value.step
        if (step == YaadStep.Reading || step is YaadStep.Review) return
        savedState[KEY_URI] = null
        setStep(YaadStep.Review(ReviewDraft.typed(), unsure = emptyList()))
    }

    /** Reads the same photo again after an error. */
    fun retry() {
        val uri = savedState.get<String>(KEY_URI) ?: return
        if (readJob?.isActive == true) return
        start(uri)
    }

    private fun start(uri: String) {
        if (!connectivity.isOnline()) {
            setStep(YaadStep.Error(AiError.OFFLINE))
            return
        }
        setStep(YaadStep.Reading)
        readJob = viewModelScope.launch {
            try {
                val result = withRetry(random = random, onRetry = { e -> _uiState.update { it.copy(retrying = e) } }) {
                    reader.read(uri, today())
                }
                _uiState.update { it.copy(retrying = null) }
                when (result) {
                    is PhotoResult.Read -> {
                        log("Review: kind=${result.note.kind.wire} unsure=${result.unsure.size}")
                        setStep(YaadStep.Review(ReviewDraft.of(result.note, uri), result.unsure))
                    }
                    PhotoResult.Unreadable -> {
                        log("Unreadable")
                        setStep(YaadStep.Unreadable)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                log("Read failed: ${e.aiError()}")
                _uiState.update { it.copy(retrying = null) }
                setStep(YaadStep.Error(e.aiError()))
            }
        }
    }

    /** Every edit on the Review page goes through here, so it is saved for a rotation at once. */
    fun edit(change: (ReviewDraft) -> ReviewDraft) {
        val review = _uiState.value.step as? YaadStep.Review ?: return
        setStep(review.copy(draft = change(review.draft)))
    }

    /** Saves the edited note. A field that isn't a number keeps the page open. */
    fun save() {
        val review = _uiState.value.step as? YaadStep.Review ?: return
        if (!review.draft.amountValid || !review.draft.canSave) return
        val note = review.draft.toNote()
        sizeJob?.cancel()
        _uiState.update { it.copy(sizes = SizeTest()) }
        setStep(YaadStep.Idle)
        viewModelScope.launch {
            val id = store.insert(note)
            log("Saved note $id: kind=${note.kind.wire}")
            scheduler?.indexSoon()
        }
    }

    /** Drops the note and the app's copy of its photo. */
    fun discard() {
        readJob?.cancel()
        sizeJob?.cancel()
        val path = (_uiState.value.step as? YaadStep.Review)?.draft?.photoPath
        setStep(YaadStep.Idle)
        _uiState.update { it.copy(retrying = null, sizes = SizeTest()) }
        if (path != null) viewModelScope.launch { reader.delete(path) }
    }

    /** Course step 6: the photo under review sent again at 384, 1024 and 2048 px. */
    fun compareSizes() {
        val uri = (_uiState.value.step as? YaadStep.Review)?.draft?.sourceUri ?: return
        if (sizeJob?.isActive == true) return
        if (!connectivity.isOnline()) {
            _uiState.update { it.copy(sizes = SizeTest(error = AiError.OFFLINE)) }
            return
        }
        _uiState.update { it.copy(sizes = SizeTest(running = true)) }
        sizeJob = viewModelScope.launch {
            try {
                val rows = reader.compareSizes(uri, today())
                _uiState.update { it.copy(sizes = SizeTest(rows = rows)) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(sizes = SizeTest(error = e.aiError())) }
            }
        }
    }

    private fun setStep(step: YaadStep) {
        _uiState.update { it.copy(step = step) }
        persist(step)
    }

    private fun persist(step: YaadStep) {
        savedState[KEY_STEP] = when (step) {
            YaadStep.Idle -> null
            YaadStep.Reading -> STEP_READING
            is YaadStep.Review -> STEP_REVIEW
            YaadStep.Unreadable -> STEP_UNREADABLE
            is YaadStep.Error -> step.error.name
        }
        if (step is YaadStep.Review) {
            val d = step.draft
            savedState[KEY_KIND] = d.kind.wire
            savedState[KEY_TITLE] = d.title
            savedState[KEY_DATE] = d.date
            savedState[KEY_AMOUNT] = d.amount
            savedState[KEY_TODOS] = d.todos
            savedState[KEY_TEXT] = d.text
            savedState[KEY_PHOTO] = d.photoPath
            savedState[KEY_UNSURE] = ArrayList(step.unsure)
        }
    }

    /** After the system killed the app: back to where the person was. A read that was cut off starts again. */
    private fun restore() {
        val source = savedState.get<String>(KEY_SOURCE)?.let { name -> PhotoSource.entries.firstOrNull { it.name == name } }
        _uiState.update { it.copy(lastSource = source) }
        val uri = savedState.get<String>(KEY_URI)
        when (val step = savedState.get<String>(KEY_STEP)) {
            null -> Unit
            STEP_READING -> if (uri != null) start(uri)
            STEP_UNREADABLE -> _uiState.update { it.copy(step = YaadStep.Unreadable) }
            STEP_REVIEW -> {
                val draft = ReviewDraft(
                    kind = NoteKind.of(savedState.get<String>(KEY_KIND).orEmpty()),
                    title = savedState.get<String>(KEY_TITLE).orEmpty(),
                    date = savedState.get<String>(KEY_DATE),
                    amount = savedState.get<String>(KEY_AMOUNT).orEmpty(),
                    todos = savedState.get<String>(KEY_TODOS).orEmpty(),
                    text = savedState.get<String>(KEY_TEXT).orEmpty(),
                    photoPath = savedState.get<String>(KEY_PHOTO),
                    sourceUri = uri,
                )
                val unsure = savedState.get<ArrayList<String>>(KEY_UNSURE).orEmpty()
                _uiState.update { it.copy(step = YaadStep.Review(draft, unsure)) }
            }
            else -> {
                val error = AiError.entries.firstOrNull { it.name == step } ?: AiError.UNKNOWN
                _uiState.update { it.copy(step = YaadStep.Error(error)) }
            }
        }
    }

    private companion object {
        const val KEY_STEP = "yaad_step"
        const val KEY_URI = "yaad_uri"
        const val KEY_SOURCE = "yaad_source"
        const val KEY_KIND = "yaad_kind"
        const val KEY_TITLE = "yaad_title"
        const val KEY_DATE = "yaad_date"
        const val KEY_AMOUNT = "yaad_amount"
        const val KEY_TODOS = "yaad_todos"
        const val KEY_TEXT = "yaad_text"
        const val KEY_PHOTO = "yaad_photo"
        const val KEY_UNSURE = "yaad_unsure"
        const val STEP_READING = "reading"
        const val STEP_REVIEW = "review"
        const val STEP_UNREADABLE = "unreadable"
    }
}

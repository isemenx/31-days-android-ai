package com.isem.thirtyonedaysofandroidai.presentation.localchat

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.isem.thirtyonedaysofandroidai.domain.ModelSlot
import com.isem.thirtyonedaysofandroidai.domain.OnDeviceLlm
import com.isem.thirtyonedaysofandroidai.domain.sendMeasured
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

// The model and its file come from Koin (see di/AppModules.kt); tests pass a fake and a temp file.
// The ViewModel outlives a rotation, so the engine it owns is loaded once per screen, not per
// configuration. [now] is SystemClock.elapsedRealtime in the app. [slot] is shared with the Model
// bench (Day 11), so only one of them keeps a model in memory.
class LocalChatViewModel(
    private val llm: OnDeviceLlm,
    private val modelFile: File,
    private val background: CoroutineDispatcher,
    private val now: () -> Long,
    private val slot: ModelSlot = ModelSlot(),
    private val log: (String) -> Unit = {},
) : ViewModel() {

    private val _uiState = MutableStateFlow(LocalChatUiState())
    val uiState: StateFlow<LocalChatUiState> = _uiState.asStateFlow()

    private var reply: Job? = null
    private var loading: Job? = null
    private var starting: Job? = null
    private var nextId = 0L

    init {
        // A missing file shows the adb command at once, before anyone taps Load.
        viewModelScope.launch {
            if (!withContext(background) { modelFile.exists() }) _uiState.update { it.copy(model = missing()) }
        }
    }

    fun onDraftChange(text: String) = _uiState.update { it.copy(draft = text) }

    /** Loads the model once, off the main thread. Again only after a failure or a missing file. */
    fun load() {
        val current = _uiState.value.model
        if (current is ModelState.Loading || current is ModelState.Loaded) return
        _uiState.update { it.copy(model = ModelState.Loading) }
        loading = viewModelScope.launch {
            if (!withContext(background) { modelFile.exists() }) {
                _uiState.update { it.copy(model = missing()) }
                return@launch
            }
            val next = try {
                // The bench may hold another model: it closes it before this one loads.
                slot.take(this@LocalChatViewModel) { releaseForOther() }
                val ms = llm.load(modelFile)
                log("Loaded on ${llm.backend} in $ms ms")
                ModelState.Loaded(llm.backend, ms)
            } catch (e: CancellationException) {
                throw e
            } catch (e: OutOfMemoryError) {
                log("Load: out of memory")
                ModelState.Failed(LoadError.OUT_OF_MEMORY)
            } catch (e: Exception) {
                log("Load failed: ${e.message}")
                ModelState.Failed(LoadError.LOAD_FAILED)
            }
            _uiState.update { it.copy(model = next) }
        }
    }

    fun send() {
        val state = _uiState.value
        if (!state.canSend) return
        val text = state.draft.trim()
        val question = LocalMessage(id = nextId++, fromUser = true, text = text)
        val answerId = nextId++
        _uiState.update {
            it.copy(
                messages = it.messages + question + LocalMessage(id = answerId, fromUser = false, text = ""),
                draft = "",
                isStreaming = true,
            )
        }
        reply = viewModelScope.launch {
            try {
                val stats = llm.sendMeasured(text, now) { piece -> updateReply(answerId) { it.copy(text = it.text + piece) } }
                log("First token ${stats.firstTokenMs} ms · ${"%.1f".format(stats.tokensPerSecond)} tokens/s")
                updateReply(answerId) { it.copy(stats = stats) }
            } catch (e: CancellationException) {
                log("Reply stopped: ${e::class.simpleName} ${e.message}")
                updateReply(answerId) { it.copy(end = ReplyEnd.STOPPED) }
                throw e
            } catch (e: OutOfMemoryError) {
                log("Reply: out of memory")
                updateReply(answerId) { it.copy(end = ReplyEnd.OUT_OF_MEMORY) }
            } catch (e: Exception) {
                log("Reply failed: ${e.message}")
                updateReply(answerId) { it.copy(end = ReplyEnd.FAILED) }
            } finally {
                _uiState.update { it.copy(isStreaming = false) }
            }
        }
    }

    /** Cancels the collecting coroutine; the reply keeps what it has and says it was stopped. */
    fun stop() {
        reply?.cancel()
    }

    /** Clears the list and starts a fresh conversation on the loaded engine: no reload. */
    fun newChat() {
        // A second tap while the first one runs would close the same native conversation twice.
        if (!_uiState.value.isLoaded || starting?.isActive == true) return
        starting = viewModelScope.launch {
            reply?.cancelAndJoin()
            try {
                withContext(background) { llm.newChat() }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                log("New chat failed: ${e.message}")
            }
            _uiState.update { it.copy(messages = emptyList(), isStreaming = false) }
        }
    }

    /**
     * The Model bench needs the memory: stops whatever is running, closes the engine and shows
     * Load again. The chat history goes with the engine.
     */
    private suspend fun releaseForOther() {
        listOfNotNull(reply, loading, starting).forEach { it.cancelAndJoin() }
        withContext(background) { llm.close() }
        log("Closed for the model bench")
        _uiState.update { it.copy(model = ModelState.Released, messages = emptyList(), isStreaming = false) }
    }

    /**
     * viewModelScope is already cancelled here, but a reply's native call or a load's blocking
     * initialize() may still be running on the background thread. The engine is closed only after
     * they finish, so it is never freed while in use, and an engine that finishes loading late is
     * closed rather than leaked.
     */
    override fun onCleared() {
        val running = listOfNotNull(reply, loading, starting)
        CoroutineScope(background).launch {
            running.forEach { it.cancelAndJoin() }
            llm.close()
            slot.leave(this@LocalChatViewModel)
        }
    }

    private fun missing() = ModelState.Missing(folder = modelFile.parent.orEmpty(), fileName = modelFile.name)

    private fun updateReply(id: Long, change: (LocalMessage) -> LocalMessage) = _uiState.update { state ->
        state.copy(messages = state.messages.map { if (it.id == id) change(it) else it })
    }
}

package com.isem.thirtyonedaysofandroidai.presentation.routing

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.isem.thirtyonedaysofandroidai.domain.AiRequest
import com.isem.thirtyonedaysofandroidai.domain.CloudPolicy
import com.isem.thirtyonedaysofandroidai.domain.CloudPolicyStore
import com.isem.thirtyonedaysofandroidai.domain.Conditions
import com.isem.thirtyonedaysofandroidai.domain.RouterEvent
import com.isem.thirtyonedaysofandroidai.domain.InferenceEngine
import com.isem.thirtyonedaysofandroidai.domain.Kind
import com.isem.thirtyonedaysofandroidai.domain.ModelSlot
import com.isem.thirtyonedaysofandroidai.domain.nextExample
import com.isem.thirtyonedaysofandroidai.domain.RoutingRules
import com.isem.thirtyonedaysofandroidai.domain.aiError
import com.isem.thirtyonedaysofandroidai.domain.answer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.random.Random

/**
 * Day 14: the Routing tab. Every Send reads the conditions fresh and collects [answer] on Day 13's
 * engines. The phone's model is prepared once while the tab is on screen and the model is
 * downloaded ([onForeground]), and closed when the app goes to the background or the tab is left
 * ([onBackground]). It holds the shared [slot] (Day 11), so a chat, bench or harness that loads a
 * model makes it let go first; the next Send prepares it again. Opening the tab only takes a free
 * slot, so a running bench or harness goes on (/verify); a Send, like the chat's Load, takes it.
 */
class RoutingViewModel(
    private val modelExists: () -> Boolean,
    modelReady: Flow<Boolean>,
    private val newDeviceEngine: () -> InferenceEngine,
    private val cloud: InferenceEngine,
    private val readConditions: (deviceReady: Boolean, policy: CloudPolicy) -> Conditions,
    private val policyStore: CloudPolicyStore,
    private val rules: RoutingRules,
    private val background: CoroutineDispatcher,
    private val now: () -> Long,
    private val slot: ModelSlot = ModelSlot(),
    private val log: (String) -> Unit = {},
    private val random: Random = Random.Default,
) : ViewModel() {

    private val _uiState = MutableStateFlow(RoutingUiState())
    val uiState: StateFlow<RoutingUiState> = _uiState.asStateFlow()

    private var engine: InferenceEngine? = null
    private var preparing: Job? = null
    private var answering: Job? = null
    private var closing: Job? = null
    private var foreground = false

    init {
        viewModelScope.launch { policyStore.policy.collect { policy -> _uiState.update { it.copy(policy = policy) } } }
        viewModelScope.launch {
            modelReady.collect { ready ->
                if (ready) {
                    prepareIfNeeded(preempt = false)
                } else {
                    // The file is gone or downloading again: a model that failed may load once it's back.
                    _uiState.update { if (it.device == DeviceStatus.FAILED) it.copy(device = DeviceStatus.NOT_DOWNLOADED) else it }
                }
            }
        }
    }

    fun setKind(kind: Kind) = _uiState.update { it.copy(kind = kind) }

    fun setPrompt(prompt: String) = _uiState.update { it.copy(prompt = prompt) }

    fun setPrivate(private: Boolean) = _uiState.update { it.copy(private = private) }

    /** Fills the field with Day 13's prompt for the chosen task, the one the rules were measured on. */
    /** Fills in one of three prepared prompts for the chosen task, a different one on every tap. */
    fun useExample() = _uiState.update { it.copy(prompt = nextExample(it.kind, it.prompt, random)) }

    fun setPolicy(policy: CloudPolicy) {
        viewModelScope.launch { policyStore.set(policy) }
    }

    /** The tab is on screen and the app is in front. */
    fun onForeground() {
        foreground = true
        prepareIfNeeded(preempt = false)
    }

    /** The app went to the background or the tab was left: the model's memory goes back to the phone. */
    fun onBackground() {
        foreground = false
        closing = viewModelScope.launch {
            closeEngine(DeviceStatus.RELEASED)
            slot.leave(this@RoutingViewModel)
        }
    }

    fun send() {
        val start = _uiState.value
        if (!start.canSend) return
        _uiState.update { it.copy(isAnswering = true, reply = "", source = null, blocked = null, error = null) }
        answering = viewModelScope.launch {
            try {
                // The file may have been deleted since the model loaded; otherwise wait for a load in progress.
                if (!withContext(background) { modelExists() }) {
                    closeEngine(DeviceStatus.NOT_DOWNLOADED)
                    slot.leave(this@RoutingViewModel)
                } else {
                    prepareIfNeeded(preempt = true)?.join()
                }
                val conditions = withContext(background) { readConditions(engine != null, _uiState.value.policy) }
                log("Conditions: $conditions")
                val request = AiRequest(start.kind, start.prompt.trim(), start.private)
                // Collected on [background] itself (the phone's model is a native call); a flowOn channel
                // would drop the label when the first engine fails with no backup.
                withContext(background) {
                    answer(request, conditions, rules, engine, cloud, now) { decision ->
                        log(
                            "${decision.kind} → ${decision.route} · ${decision.why}" +
                                (if (decision.fellBack) " · fell back" else "") + " · ${decision.totalMs} ms",
                        )
                        _uiState.update { it.copy(decisions = (listOf(decision) + it.decisions).take(MAX_DECISIONS)) }
                    }.collect { event ->
                        when (event) {
                            is RouterEvent.Source -> _uiState.update { it.copy(source = SourceLabel(event.where, event.why)) }
                            is RouterEvent.Piece -> _uiState.update { it.copy(reply = it.reply + event.text) }
                            RouterEvent.Reset -> _uiState.update { it.copy(reply = "") }
                            is RouterEvent.Blocked -> {
                                log("${request.kind} blocked · ${event.why}")
                                _uiState.update { it.copy(blocked = event.why) }
                            }
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                log("${start.kind} failed: ${e.message}")
                _uiState.update { it.copy(error = e.aiError()) }
            } finally {
                _uiState.update { it.copy(isAnswering = false) }
            }
        }
    }

    fun stop() {
        answering?.cancel()
    }

    /**
     * Starts loading the phone's model unless it's loaded, loading, not wanted now, or not on the phone.
     * Without [preempt] it gives way to another tab's model and the next Send loads it.
     */
    private fun prepareIfNeeded(preempt: Boolean): Job? {
        if (preparing?.isActive == true) return preparing
        if (!foreground || !modelExists()) return null
        // A load that failed (OOM included) would fail again and make every Send wait: the cloud answers
        // until the model is downloaded again (/verify).
        if (_uiState.value.device == DeviceStatus.FAILED) return null
        if (engine != null && closing?.isActive != true) return null
        preparing = viewModelScope.launch {
            // Back in front before the model finished closing: load it again once it has.
            closing?.join()
            if (engine != null) return@launch
            val release = ModelSlot.Release { closeEngine(DeviceStatus.RELEASED) }
            if (preempt) {
                slot.take(this@RoutingViewModel, release)
            } else if (!slot.takeIfFree(this@RoutingViewModel, release)) {
                _uiState.update { it.copy(device = DeviceStatus.RELEASED) }
                return@launch
            }
            _uiState.update { it.copy(device = DeviceStatus.LOADING) }
            val candidate = newDeviceEngine()
            try {
                val start = now()
                withContext(background) { candidate.prepare() }
                engine = candidate
                log("${candidate.name} ready in ${now() - start} ms")
                _uiState.update { it.copy(device = DeviceStatus.READY) }
            } catch (e: CancellationException) {
                withContext(NonCancellable + background) { candidate.close() }
                throw e
            } catch (e: Throwable) {
                // OutOfMemoryError included: the router then uses the cloud.
                log("The model didn't load: ${e.message}")
                withContext(NonCancellable + background) { candidate.close() }
                slot.leave(this@RoutingViewModel)
                _uiState.update { it.copy(device = DeviceStatus.FAILED) }
            }
        }
        return preparing
    }

    /** Stops the reply and the load in progress (leaving the screen stops the work), then closes the model once. */
    private suspend fun closeEngine(status: DeviceStatus) {
        val current = currentJobs()
        current.forEach { it.cancelAndJoin() }
        engine?.let { loaded ->
            engine = null
            withContext(NonCancellable + background) { loaded.close() }
            log("${loaded.name} closed")
        }
        // RELEASED (background, another tab) keeps a failure: closing nothing doesn't make it load.
        _uiState.update {
            if (it.device == DeviceStatus.FAILED && status == DeviceStatus.RELEASED) it else it.copy(device = status)
        }
    }

    // A Send that is itself closing the model (the file was deleted) mustn't wait for its own job.
    private suspend fun currentJobs(): List<Job> {
        val self = currentCoroutineContext()[Job]
        return listOfNotNull(preparing, answering).filter { it !== self && it.isActive }
    }

    override fun onCleared() {
        val running = listOfNotNull(answering, preparing)
        val loaded = engine
        engine = null
        CoroutineScope(background).launch {
            running.forEach { it.cancelAndJoin() }
            loaded?.close()
            slot.leave(this@RoutingViewModel)
        }
    }
}

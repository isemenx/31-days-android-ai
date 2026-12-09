package com.isem.thirtyonedaysofandroidai.presentation.summary

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.isem.thirtyonedaysofandroidai.domain.AiError
import com.isem.thirtyonedaysofandroidai.domain.AiException
import com.isem.thirtyonedaysofandroidai.domain.BlockReason
import com.isem.thirtyonedaysofandroidai.domain.CloudReason
import com.isem.thirtyonedaysofandroidai.domain.CloudSummarizer
import com.isem.thirtyonedaysofandroidai.domain.Connectivity
import com.isem.thirtyonedaysofandroidai.domain.Event
import com.isem.thirtyonedaysofandroidai.domain.NanoErrorCode
import com.isem.thirtyonedaysofandroidai.domain.OnDeviceException
import com.isem.thirtyonedaysofandroidai.domain.OnDeviceSummarizer
import com.isem.thirtyonedaysofandroidai.domain.Route
import com.isem.thirtyonedaysofandroidai.domain.SummarySource
import com.isem.thirtyonedaysofandroidai.domain.aiError
import com.isem.thirtyonedaysofandroidai.domain.chooseRoute
import com.isem.thirtyonedaysofandroidai.domain.summarizeWithFallback
import com.isem.thirtyonedaysofandroidai.domain.withRetry
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.random.Random

// Nano, the cloud and connectivity come from Koin (see di/AppModules.kt); tests pass fakes.
// [now] is SystemClock.elapsedRealtime in the app, as the course asks.
class SummaryViewModel(
    private val nano: OnDeviceSummarizer,
    private val cloud: CloudSummarizer,
    private val connectivity: Connectivity,
    private val background: CoroutineDispatcher,
    private val now: () -> Long,
    private val log: (String) -> Unit = {},
    private val random: Random = Random.Default,
) : ViewModel() {

    private val _uiState = MutableStateFlow(SummaryUiState())
    val uiState: StateFlow<SummaryUiState> = _uiState.asStateFlow()

    private var job: Job? = null
    private var lastText: String? = null

    /**
     * Every cloud call goes through here. The switch and the network are checked at the moment of
     * the call (the user may turn the cloud off while Nano works), offline fails at once (Day 7), and
     * only the cloud request is retried, never Nano. A retry also stops if the cloud was turned off.
     */
    private val guardedCloud = CloudSummarizer { text ->
        flow {
            if (!connectivity.isOnline()) throw AiException(AiError.OFFLINE)
            var streamed = false
            // A stream that has shown text can't start over, so only an empty one is retried.
            withRetry(random = random, onRetry = ::showRetry, canRetry = { !streamed }) {
                // Checked before every try: the switch may have changed during the wait.
                if (!_uiState.value.cloudAllowed) throw CloudTurnedOffException()
                cloud.summarize(text).collect {
                    streamed = true
                    emit(it)
                }
            }
        }
    }

    init {
        // Once, off the main thread: check, download if needed, warm the engine.
        viewModelScope.launch {
            val ready = try {
                withContext(background) {
                    nano.ensureReady { progress -> _uiState.update { it.copy(nano = NanoState.Downloading(progress)) } }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                log("ensureReady failed: $e")
                false
            }
            _uiState.update { it.copy(nano = if (ready) NanoState.Ready else NanoState.Unavailable) }
        }
    }

    fun setCloudAllowed(allowed: Boolean) = _uiState.update { it.copy(cloudAllowed = allowed) }

    fun summarise(text: String) {
        val state = _uiState.value
        if (state.running || state.nano == NanoState.Checking) return
        lastText = text
        val events: Flow<Event> = when (val route = chooseRoute(text, state.nano == NanoState.Ready, state.cloudAllowed)) {
            is Route.Blocked -> {
                _uiState.update { it.cleared().copy(blocked = route.why) }
                return
            }
            Route.OnDevice -> summarizeWithFallback(text, nano, guardedCloud, cloudAllowed = { _uiState.value.cloudAllowed })
            is Route.Cloud -> {
                // Offline fails at once, without calling the model (Day 7).
                if (!connectivity.isOnline()) {
                    _uiState.update { it.cleared().copy(source = SummarySource.Cloud(route.why), error = SummaryError.Ai(AiError.OFFLINE)) }
                    return
                }
                flow {
                    emit(Event.Source(SummarySource.Cloud(route.why)))
                    emitAll(guardedCloud.summarize(text).map { Event.Piece(it) })
                }
            }
        }
        run(events)
    }

    private fun run(events: Flow<Event>) {
        _uiState.update { it.cleared().copy(running = true) }
        job = viewModelScope.launch {
            try {
                val start = now()
                events.collect { event -> show(event, start) }
                _uiState.update { it.copy(running = false, retrying = null, doneMs = now() - start) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: CloudTurnedOffException) {
                val why = (_uiState.value.source as? SummarySource.Cloud)?.why ?: CloudReason.NoNano
                _uiState.update { it.cleared().copy(blocked = BlockReason.CloudOff(why)) }
            } catch (e: Exception) {
                log("summary failed: $e")
                _uiState.update { it.copy(running = false, retrying = null, error = e.toSummaryError()) }
            }
        }
    }

    private fun show(event: Event, start: Long) = _uiState.update {
        when (event) {
            is Event.Source -> it.copy(source = event.source)
            is Event.Piece -> it.copy(
                answer = it.answer + event.text,
                firstWordsMs = it.firstWordsMs ?: (now() - start).takeIf { event.text.isNotBlank() },
                retrying = null,
            )
            Event.Reset -> it.copy(answer = "", firstWordsMs = null)
        }
    }

    /** Runs the last text again (the Retry button on the error card). */
    fun retry() {
        lastText?.let(::summarise)
    }

    /** Stops the summary and keeps whatever text has arrived so far. */
    fun cancel() {
        if (!_uiState.value.running) return
        job?.cancel()
        job = null
        _uiState.update { it.copy(running = false, cancelled = true, retrying = null) }
    }

    private fun showRetry(error: AiError) = _uiState.update { it.copy(retrying = error) }

    override fun onCleared() {
        nano.close()
    }
}

/** The user turned the cloud off before a cloud call started. */
private class CloudTurnedOffException : Exception()

private fun SummaryUiState.cleared() = copy(
    running = false, source = null, answer = "", firstWordsMs = null, doneMs = null,
    cancelled = false, blocked = null, retrying = null, error = null,
)

private fun Throwable.toSummaryError(): SummaryError = when {
    this is OnDeviceException && code == NanoErrorCode.BACKGROUND_USE_BLOCKED -> SummaryError.Paused
    this is OnDeviceException -> SummaryError.OnDevice(code)
    else -> SummaryError.Ai(aiError())
}

package com.isem.thirtyonedaysofandroidai.presentation.device

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.isem.thirtyonedaysofandroidai.domain.DeviceFacts
import com.isem.thirtyonedaysofandroidai.domain.DeviceInfo
import com.isem.thirtyonedaysofandroidai.domain.Fit
import com.isem.thirtyonedaysofandroidai.domain.LocalModel
import com.isem.thirtyonedaysofandroidai.domain.NanoChecker
import com.isem.thirtyonedaysofandroidai.domain.NanoStatus
import com.isem.thirtyonedaysofandroidai.domain.biggestWith
import com.isem.thirtyonedaysofandroidai.domain.catalogue
import com.isem.thirtyonedaysofandroidai.domain.fitOf
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** One row of the catalogue: the model and whether it fits this phone. */
data class ModelRow(val model: LocalModel, val fit: Fit)

data class DeviceUiState(
    /** Null until the facts are read. */
    val facts: DeviceFacts? = null,
    /** Null while AICore is being asked. */
    val nano: NanoStatus? = null,
    val rows: List<ModelRow> = emptyList(),
    /** The biggest model marked Fits, or null if none fits. */
    val biggestFit: LocalModel? = null,
    /** The biggest model marked Tight; shown on the card only when nothing fits. */
    val biggestTight: LocalModel? = null,
) {
    /** The card is shared only once it has both the facts and the Nano answer. */
    val canShare: Boolean get() = facts != null && nano != null
}

/**
 * "Can my phone run AI?" (Day 8). Reads the facts once and asks AICore once, both on [background],
 * when the tab first opens; the ViewModel keeps them across rotation and tab switches.
 */
class DeviceViewModel(
    private val deviceInfo: DeviceInfo,
    private val nanoChecker: NanoChecker,
    private val background: CoroutineDispatcher,
) : ViewModel() {

    private val _uiState = MutableStateFlow(DeviceUiState())
    val uiState: StateFlow<DeviceUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            val facts = withContext(background) { deviceInfo.read() }
            _uiState.update {
                it.copy(
                    facts = facts,
                    rows = catalogue.map { model -> ModelRow(model, fitOf(model, facts)) },
                    biggestFit = biggestWith(Fit.FITS, facts),
                    biggestTight = biggestWith(Fit.TIGHT, facts),
                )
            }
        }
        // Separately, so the facts show while AICore answers.
        viewModelScope.launch {
            val nano = withContext(background) { nanoChecker.check() }
            _uiState.update { it.copy(nano = nano) }
        }
    }
}

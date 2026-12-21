package com.isem.thirtyonedaysofandroidai.presentation.yaad

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.isem.thirtyonedaysofandroidai.domain.FactStore
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** [facts] is null until DataStore has answered, so the screen doesn't flash "Nothing remembered". */
data class MemoryUiState(val facts: List<String>? = null)

class MemoryViewModel(private val memory: FactStore) : ViewModel() {
    val uiState: StateFlow<MemoryUiState> = memory.facts
        .map { MemoryUiState(it.reversed()) } // newest first
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), MemoryUiState())

    fun forget(fact: String) {
        viewModelScope.launch { memory.forget(fact) }
    }

    fun forgetAll() {
        viewModelScope.launch { memory.forgetAll() }
    }
}

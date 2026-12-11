package com.isem.thirtyonedaysofandroidai.presentation.localchat

import com.isem.thirtyonedaysofandroidai.domain.ReplyStats

/** The top card: where the model is. */
sealed interface ModelState {
    data object NotLoaded : ModelState

    /** Closed so the Model bench (Day 11) could load its models: Load brings it back. */
    data object Released : ModelState

    /** No file at [folder]: the card shows the `adb push` command. */
    data class Missing(val folder: String, val fileName: String) : ModelState

    data object Loading : ModelState

    data class Loaded(val backend: String, val loadMs: Long) : ModelState

    data class Failed(val error: LoadError) : ModelState
}

enum class LoadError { OUT_OF_MEMORY, LOAD_FAILED }

/** How a reply ended, when it didn't finish normally. */
enum class ReplyEnd { STOPPED, OUT_OF_MEMORY, FAILED }

/** A chat line. A model reply grows while it streams; [stats] arrive when it is done. */
data class LocalMessage(
    val id: Long,
    val fromUser: Boolean,
    val text: String,
    val stats: ReplyStats? = null,
    val end: ReplyEnd? = null,
)

data class LocalChatUiState(
    val model: ModelState = ModelState.NotLoaded,
    val messages: List<LocalMessage> = emptyList(),
    val draft: String = "",
    val isStreaming: Boolean = false,
) {
    val isLoaded: Boolean get() = model is ModelState.Loaded
    val canSend: Boolean get() = isLoaded && !isStreaming && draft.isNotBlank()
}

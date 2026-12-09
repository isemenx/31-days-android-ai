package com.isem.thirtyonedaysofandroidai.presentation.summary

import com.isem.thirtyonedaysofandroidai.domain.AiError
import com.isem.thirtyonedaysofandroidai.domain.BlockReason
import com.isem.thirtyonedaysofandroidai.domain.SummarySource

/** Gemini Nano on this phone, as the status chip shows it. */
sealed interface NanoState {
    data object Checking : NanoState
    data class Downloading(val progress: Float) : NanoState
    data object Ready : NanoState
    data object Unavailable : NanoState
}

/** A summary that failed and didn't go to the cloud. */
sealed interface SummaryError {
    data class Ai(val error: AiError) : SummaryError
    /** Nano failed and the cloud was off (or the error keeps the text on the phone). */
    data class OnDevice(val code: Int) : SummaryError
    /** BACKGROUND_USE_BLOCKED: the app wasn't in front. Try again, the text stays on the phone. */
    data object Paused : SummaryError
}

data class SummaryUiState(
    val nano: NanoState = NanoState.Checking,
    val cloudAllowed: Boolean = true,
    val running: Boolean = false,
    val source: SummarySource? = null,
    val answer: String = "",
    val firstWordsMs: Long? = null,
    val doneMs: Long? = null,
    val cancelled: Boolean = false,
    val blocked: BlockReason? = null,
    /** Set while a temporary cloud error waits for the next try ("Trying again…"). */
    val retrying: AiError? = null,
    val error: SummaryError? = null,
)

package com.isem.thirtyonedaysofandroidai.presentation.routing

import com.isem.thirtyonedaysofandroidai.domain.AiError
import com.isem.thirtyonedaysofandroidai.domain.CloudPolicy
import com.isem.thirtyonedaysofandroidai.domain.Decision
import com.isem.thirtyonedaysofandroidai.domain.Kind
import com.isem.thirtyonedaysofandroidai.domain.Where
import com.isem.thirtyonedaysofandroidai.domain.Why

/** The phone's model as the router sees it. Only [READY] makes `deviceReady` true. */
enum class DeviceStatus { NOT_DOWNLOADED, LOADING, READY, RELEASED, FAILED }

/** The label above a reply: where it runs and why. */
data class SourceLabel(val where: Where, val why: Why)

/** The three pages of the Routing tab, switched without a navigation library. */
enum class RoutingPage { CHAT, SETTINGS, LOG }

data class RoutingUiState(
    val kind: Kind = Kind.SHORT,
    val prompt: String = "",
    val private: Boolean = false,
    val policy: CloudPolicy = CloudPolicy.WIFI_ONLY,
    val device: DeviceStatus = DeviceStatus.NOT_DOWNLOADED,
    val source: SourceLabel? = null,
    val reply: String = "",
    val isAnswering: Boolean = false,
    val blocked: Why? = null,
    val error: AiError? = null,
    /** The last [MAX_DECISIONS] decisions, newest first. In memory only. */
    val decisions: List<Decision> = emptyList(),
) {
    val canSend: Boolean get() = prompt.isNotBlank() && !isAnswering
}

const val MAX_DECISIONS = 50

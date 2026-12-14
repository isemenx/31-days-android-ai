package com.isem.thirtyonedaysofandroidai.domain

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

/**
 * Day 14: the router. The course's `Router.kt`, kept pure: no `Context`, `PowerManager` or
 * `SystemClock` here (the conditions are read in `data/Router.kt`, the clock is injected), so every
 * rule runs in a JVM test. One change from the course: the reasons are a [Why] instead of English
 * text, so the screen takes its words from `strings.xml`. `RoutingRoute` and `RouterEvent` are the course's
 * `Route` and `Event`, renamed because Day 9's summariser already has those names.
 */

enum class Kind { SHORT, SUMMARY, JSON }

enum class CloudPolicy { NEVER, WIFI_ONLY, ALLOWED }

/** What the user wants. */
data class AiRequest(val kind: Kind, val prompt: String, val private: Boolean = false)

/** What is true right now. */
data class Conditions(
    val deviceReady: Boolean,
    val online: Boolean,
    val metered: Boolean,
    val powerSave: Boolean,
    val thermal: Int,
    val cloudPolicy: CloudPolicy,
)

/** `PowerManager.THERMAL_STATUS_SEVERE`, a constant here so the domain needs no Android import. */
const val THERMAL_STATUS_SEVERE = 3

/**
 * The only place the measurements live (Day 13 on the Pixel 8 Pro). The phone wins short and json:
 * first token 387–396 ms against the cloud's 521–1,066 ms. The cloud wins summary: done in 854 ms
 * against 8,868 ms. `LocalLlm` gives Gemma 4 E2B a 4,096-token context; ~1,000 stay for the reply.
 */
data class RoutingRules(
    val deviceMaxInputTokens: Int = 3_000,
    val deviceWins: Set<Kind> = setOf(Kind.SHORT, Kind.JSON),
)

fun cloudOk(req: AiRequest, c: Conditions): Boolean =
    !req.private && c.online && when (c.cloudPolicy) {
        CloudPolicy.NEVER -> false
        CloudPolicy.WIFI_ONLY -> !c.metered
        CloudPolicy.ALLOWED -> true
    }

/** [estimateTokens] is Day 9's characters / 4: optimistic for Ukrainian, which takes more tokens. */
fun deviceOk(req: AiRequest, c: Conditions, rules: RoutingRules): Boolean =
    c.deviceReady && estimateTokens(req.prompt) <= rules.deviceMaxInputTokens

/** Why a request went where it went. The screen and the route log turn it into words. */
enum class Why {
    NOT_DOWNLOADED_NO_CLOUD,
    TOO_LONG_NO_CLOUD,

    /** Final check: a private request blocked because of the switch, not because the cloud is down. */
    NOT_DOWNLOADED_PRIVATE,
    TOO_LONG_PRIVATE,
    PRIVATE,
    OFFLINE,

    /** Final check: on mobile data with Wi-Fi only, "cloud is off in settings" read as if it were Never. */
    MOBILE_DATA,
    CLOUD_OFF,
    DEVICE_NOT_READY,
    TOO_LONG,
    PHONE_HOT,
    BATTERY_SAVER,
    FASTER_HERE,
    BETTER_IN_CLOUD,
    DEVICE_FAILED,
    CLOUD_FAILED,
}

sealed interface RoutingRoute {
    val why: Why

    data class Device(override val why: Why) : RoutingRoute
    data class Cloud(override val why: Why) : RoutingRoute
    data class Blocked(override val why: Why) : RoutingRoute
}

/** Hard rules, then capability, then preference. Read from the top: the first true line wins. */
fun route(req: AiRequest, c: Conditions, rules: RoutingRules): RoutingRoute {
    val cloud = cloudOk(req, c)
    val device = deviceOk(req, c, rules)
    return when {
        !device && !cloud -> RoutingRoute.Blocked(
            when {
                !c.deviceReady && req.private -> Why.NOT_DOWNLOADED_PRIVATE
                !c.deviceReady -> Why.NOT_DOWNLOADED_NO_CLOUD
                req.private -> Why.TOO_LONG_PRIVATE
                else -> Why.TOO_LONG_NO_CLOUD
            },
        )
        !cloud -> RoutingRoute.Device(
            when {
                req.private -> Why.PRIVATE
                !c.online -> Why.OFFLINE
                c.cloudPolicy == CloudPolicy.WIFI_ONLY -> Why.MOBILE_DATA
                else -> Why.CLOUD_OFF
            },
        )
        !device -> RoutingRoute.Cloud(if (!c.deviceReady) Why.DEVICE_NOT_READY else Why.TOO_LONG)
        c.thermal >= THERMAL_STATUS_SEVERE -> RoutingRoute.Cloud(Why.PHONE_HOT)
        c.powerSave -> RoutingRoute.Cloud(Why.BATTERY_SAVER)
        req.kind in rules.deviceWins -> RoutingRoute.Device(Why.FASTER_HERE)
        else -> RoutingRoute.Cloud(Why.BETTER_IN_CLOUD)
    }
}

sealed interface RouterEvent {
    /** Where the reply comes from and why: the label above it. */
    data class Source(val where: Where, val why: Why) : RouterEvent
    data class Piece(val text: String) : RouterEvent

    /** The first engine failed: clear what it wrote, the other one starts again. */
    data object Reset : RouterEvent
    data class Blocked(val why: Why) : RouterEvent
}

/** One line of the route log. [route] is where it was sent first; [fellBack] says the other engine answered. */
data class Decision(val kind: Kind, val route: Where, val why: Why, val fellBack: Boolean, val totalMs: Long)

/**
 * The course's `answer()`: runs the route on Day 13's engines. If the first engine fails, it emits
 * [RouterEvent.Reset] and tries the other, but only if the rules allowed that engine for this request, so
 * a private request never falls back to the cloud. Cancellation is rethrown. [device] is null while
 * the phone's model isn't prepared; then [deviceOk] is false and it is never used.
 */
fun answer(
    req: AiRequest,
    c: Conditions,
    rules: RoutingRules,
    device: InferenceEngine?,
    cloud: InferenceEngine,
    now: () -> Long,
    onDecision: (Decision) -> Unit,
): Flow<RouterEvent> = flow {
    val start = now()
    val route = route(req, c, rules)
    if (route is RoutingRoute.Blocked) {
        emit(RouterEvent.Blocked(route.why))
        return@flow
    }
    val (first, backup) =
        if (route is RoutingRoute.Device) checkNotNull(device) to cloud.takeIf { cloudOk(req, c) }
        else cloud to device?.takeIf { deviceOk(req, c, rules) }
    var fellBack = false
    emit(RouterEvent.Source(first.where, route.why))
    try {
        first.generate(req.prompt).collect { emit(RouterEvent.Piece(it)) }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        if (backup == null) throw e
        fellBack = true
        emit(RouterEvent.Reset)
        emit(RouterEvent.Source(backup.where, if (first.where == Where.DEVICE) Why.DEVICE_FAILED else Why.CLOUD_FAILED))
        backup.generate(req.prompt).collect { emit(RouterEvent.Piece(it)) }
    }
    onDecision(Decision(req.kind, first.where, route.why, fellBack, now() - start))
}

/** The "Use the cloud" setting, saved between launches (DataStore in the app). Default: Wi-Fi only. */
interface CloudPolicyStore {
    val policy: Flow<CloudPolicy>

    suspend fun set(policy: CloudPolicy)
}

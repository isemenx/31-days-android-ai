package com.isem.thirtyonedaysofandroidai.domain

import assertk.assertFailure
import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isInstanceOf
import assertk.assertions.isTrue
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.EnumSource

class RouterTest {

    private val rules = RoutingRules()
    private val good = Conditions(
        deviceReady = true, online = true, metered = false,
        powerSave = false, thermal = 0, cloudPolicy = CloudPolicy.ALLOWED,
    )
    private val tooLong = "x".repeat(4 * (rules.deviceMaxInputTokens + 1))

    private fun req(kind: Kind = Kind.SUMMARY, prompt: String = "hello", private: Boolean = false) =
        AiRequest(kind, prompt, private)

    // The course's four tests.

    @Test
    fun `private never goes to the cloud, even when it is too long for the device`() {
        val r = route(req(prompt = tooLong, private = true), good, rules)
        assertThat(r).isEqualTo(RoutingRoute.Blocked(Why.TOO_LONG_PRIVATE))
    }

    @Test
    fun `offline uses the device`() {
        assertThat(route(req(), good.copy(online = false), rules)).isEqualTo(RoutingRoute.Device(Why.OFFLINE))
    }

    @Test
    fun `a model that isn't downloaded sends the request to the cloud`() {
        assertThat(route(req(Kind.SHORT), good.copy(deviceReady = false), rules))
            .isEqualTo(RoutingRoute.Cloud(Why.DEVICE_NOT_READY))
    }

    @Test
    fun `Wi-Fi only on mobile data uses the device`() {
        val c = good.copy(metered = true, cloudPolicy = CloudPolicy.WIFI_ONLY)
        assertThat(route(req(), c, rules)).isEqualTo(RoutingRoute.Device(Why.MOBILE_DATA))
    }

    @Test
    fun `too long and offline is blocked because the cloud is down, not because of privacy`() {
        assertThat(route(req(prompt = tooLong), good.copy(online = false), rules))
            .isEqualTo(RoutingRoute.Blocked(Why.TOO_LONG_NO_CLOUD))
    }

    @Test
    fun `a private request with no model is blocked with the private reason`() {
        val c = good.copy(deviceReady = false)
        assertThat(route(req(private = true), c, rules)).isEqualTo(RoutingRoute.Blocked(Why.NOT_DOWNLOADED_PRIVATE))
    }

    // One test per remaining rule.

    @ParameterizedTest
    @EnumSource(Kind::class)
    fun `a private request stays on the phone whatever the task and the conditions`(kind: Kind) {
        val everythingSaysCloud = good.copy(thermal = 4, powerSave = true)
        assertThat(route(req(kind, private = true), everythingSaysCloud, rules)).isEqualTo(RoutingRoute.Device(Why.PRIVATE))
    }

    @Test
    fun `no model and no cloud is blocked with the download reason`() {
        val c = good.copy(deviceReady = false, online = false)
        assertThat(route(req(), c, rules)).isEqualTo(RoutingRoute.Blocked(Why.NOT_DOWNLOADED_NO_CLOUD))
    }

    @Test
    fun `a text too long for the device goes to the cloud`() {
        assertThat(route(req(Kind.SHORT, tooLong), good, rules)).isEqualTo(RoutingRoute.Cloud(Why.TOO_LONG))
    }

    @Test
    fun `the token limit is inclusive`() {
        val fits = "x".repeat(4 * rules.deviceMaxInputTokens + 3)
        assertThat(deviceOk(req(prompt = fits), good, rules)).isTrue()
        assertThat(deviceOk(req(prompt = fits + "x"), good, rules)).isFalse()
    }

    @Test
    fun `cloud policy Never keeps every request on the phone`() {
        assertThat(route(req(), good.copy(cloudPolicy = CloudPolicy.NEVER), rules)).isEqualTo(RoutingRoute.Device(Why.CLOUD_OFF))
    }

    @Test
    fun `Wi-Fi only on Wi-Fi may use the cloud`() {
        val c = good.copy(cloudPolicy = CloudPolicy.WIFI_ONLY)
        assertThat(route(req(Kind.SUMMARY), c, rules)).isEqualTo(RoutingRoute.Cloud(Why.BETTER_IN_CLOUD))
    }

    @Test
    fun `Allowed uses the cloud on mobile data`() {
        assertThat(route(req(Kind.SUMMARY), good.copy(metered = true), rules)).isEqualTo(RoutingRoute.Cloud(Why.BETTER_IN_CLOUD))
    }

    @Test
    fun `a severe thermal status sends even short answers to the cloud, a moderate one doesn't`() {
        assertThat(route(req(Kind.SHORT), good.copy(thermal = THERMAL_STATUS_SEVERE), rules)).isEqualTo(RoutingRoute.Cloud(Why.PHONE_HOT))
        assertThat(route(req(Kind.SHORT), good.copy(thermal = 2), rules)).isEqualTo(RoutingRoute.Device(Why.FASTER_HERE))
    }

    @Test
    fun `battery saver sends short answers to the cloud`() {
        assertThat(route(req(Kind.JSON), good.copy(powerSave = true), rules)).isEqualTo(RoutingRoute.Cloud(Why.BATTERY_SAVER))
    }

    @Test
    fun `the Day 13 table puts short and json on the phone and summary in the cloud`() {
        assertThat(route(req(Kind.SHORT), good, rules)).isEqualTo(RoutingRoute.Device(Why.FASTER_HERE))
        assertThat(route(req(Kind.JSON), good, rules)).isEqualTo(RoutingRoute.Device(Why.FASTER_HERE))
        assertThat(route(req(Kind.SUMMARY), good, rules)).isEqualTo(RoutingRoute.Cloud(Why.BETTER_IN_CLOUD))
    }

    @Test
    fun `changing the rules changes the route, not the router`() {
        val phoneForAll = rules.copy(deviceWins = Kind.entries.toSet())
        assertThat(route(req(Kind.SUMMARY), good, phoneForAll)).isEqualTo(RoutingRoute.Device(Why.FASTER_HERE))
    }

    @Test
    fun `hard rules come before preference - offline beats a hot phone`() {
        val c = good.copy(online = false, thermal = 4, powerSave = true)
        assertThat(route(req(Kind.SUMMARY), c, rules)).isEqualTo(RoutingRoute.Device(Why.OFFLINE))
    }

    @Test
    fun `the token estimate is characters divided by four`() {
        assertThat(estimateTokens("")).isEqualTo(0)
        assertThat(estimateTokens("abcdefg")).isEqualTo(1)
        assertThat(estimateTokens("x".repeat(12_000))).isEqualTo(3_000)
    }

    // answer()

    private fun clock(vararg times: Long): () -> Long {
        val queue = ArrayDeque(times.toList())
        return { queue.removeFirst() }
    }

    private val device = FakeEngine("Device", Where.DEVICE).apply { reply = { flowOf("on ", "phone") } }
    private val cloud = FakeEngine("Cloud", Where.CLOUD).apply { reply = { flowOf("in ", "cloud") } }
    private val decisions = mutableListOf<Decision>()

    private suspend fun run(request: AiRequest, c: Conditions = good, deviceEngine: InferenceEngine? = device) =
        answer(request, c, rules, deviceEngine, cloud, clock(100, 350), decisions::add).toList()

    @Test
    fun `answer labels the source, streams the pieces and logs the decision`() = runTest {
        val events = run(req(Kind.SHORT))

        assertThat(events).containsExactly(
            RouterEvent.Source(Where.DEVICE, Why.FASTER_HERE), RouterEvent.Piece("on "), RouterEvent.Piece("phone"),
        )
        assertThat(decisions).containsExactly(Decision(Kind.SHORT, Where.DEVICE, Why.FASTER_HERE, fellBack = false, totalMs = 250))
        assertThat(cloud.generates).isEqualTo(0)
    }

    @Test
    fun `a blocked request emits only the reason and logs nothing`() = runTest {
        val events = run(req(), good.copy(deviceReady = false, online = false), deviceEngine = null)

        assertThat(events).containsExactly(RouterEvent.Blocked(Why.NOT_DOWNLOADED_NO_CLOUD))
        assertThat(decisions).isEmpty()
    }

    @Test
    fun `when the phone fails, the reply resets and the cloud answers`() = runTest {
        device.reply = { flow { emit("half"); error("GPU lost") } }

        val events = run(req(Kind.SHORT))

        assertThat(events).containsExactly(
            RouterEvent.Source(Where.DEVICE, Why.FASTER_HERE), RouterEvent.Piece("half"), RouterEvent.Reset,
            RouterEvent.Source(Where.CLOUD, Why.DEVICE_FAILED), RouterEvent.Piece("in "), RouterEvent.Piece("cloud"),
        )
        assertThat(decisions.single().fellBack).isTrue()
        assertThat(decisions.single().route).isEqualTo(Where.DEVICE)
    }

    @Test
    fun `when the cloud fails, the phone answers`() = runTest {
        cloud.reply = { flow { throw AiException(AiError.QUOTA) } }

        val events = run(req(Kind.SUMMARY))

        assertThat(events).containsExactly(
            RouterEvent.Source(Where.CLOUD, Why.BETTER_IN_CLOUD), RouterEvent.Reset,
            RouterEvent.Source(Where.DEVICE, Why.CLOUD_FAILED), RouterEvent.Piece("on "), RouterEvent.Piece("phone"),
        )
    }

    @Test
    fun `a failing private request never falls back to the cloud`() = runTest {
        device.reply = { flow { throw IllegalStateException("GPU lost") } }

        assertFailure { run(req(Kind.SHORT, private = true)) }.isInstanceOf<IllegalStateException>()
        assertThat(cloud.generates).isEqualTo(0)
        assertThat(decisions).isEmpty()
    }

    @Test
    fun `no fallback to a phone that can't take the text`() = runTest {
        cloud.reply = { flow { throw AiException(AiError.OFFLINE) } }

        assertFailure { run(req(Kind.SHORT, tooLong)) }.isInstanceOf<AiException>()
        assertThat(device.generates).isEqualTo(0)
    }

    @Test
    fun `no fallback to the cloud on Wi-Fi only over mobile data`() = runTest {
        device.reply = { flow { throw IllegalStateException("GPU lost") } }
        val c = good.copy(metered = true, cloudPolicy = CloudPolicy.WIFI_ONLY)

        assertFailure { run(req(Kind.SHORT), c) }.isInstanceOf<IllegalStateException>()
        assertThat(cloud.generates).isEqualTo(0)
    }

    @Test
    fun `the cloud answers when the phone's model is not prepared`() = runTest {
        val events = run(req(Kind.SHORT), good.copy(deviceReady = false), deviceEngine = null)

        assertThat(events.first()).isEqualTo(RouterEvent.Source(Where.CLOUD, Why.DEVICE_NOT_READY))
    }
}

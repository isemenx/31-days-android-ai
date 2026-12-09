package com.isem.thirtyonedaysofandroidai.domain

import assertk.assertFailure
import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEqualTo
import assertk.assertions.isInstanceOf
import assertk.assertions.isNull
import assertk.assertions.prop
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test

class SummaryTest {

    private val long = "x".repeat((MAX_ON_DEVICE_TOKENS + 1) * 4)

    @Test
    fun `estimateTokens is characters divided by four`() {
        assertThat(estimateTokens("")).isEqualTo(0)
        assertThat(estimateTokens("abc")).isEqualTo(0)
        assertThat(estimateTokens("x".repeat(1_400))).isEqualTo(350)
    }

    @Test
    fun `text under 400 characters is blocked, 400 is not`() {
        assertThat(chooseRoute("x".repeat(399), nanoReady = true, cloudAllowed = true))
            .isEqualTo(Route.Blocked(BlockReason.TooShort))
        assertThat(chooseRoute("x".repeat(400), nanoReady = true, cloudAllowed = true)).isEqualTo(Route.OnDevice)
    }

    @Test
    fun `too short wins even without Nano and the cloud`() {
        assertThat(chooseRoute("short", nanoReady = false, cloudAllowed = false))
            .isEqualTo(Route.Blocked(BlockReason.TooShort))
    }

    @Test
    fun `no Nano goes to the cloud, or is blocked when the cloud is off`() {
        assertThat(chooseRoute(article, nanoReady = false, cloudAllowed = true)).isEqualTo(Route.Cloud(CloudReason.NoNano))
        assertThat(chooseRoute(article, nanoReady = false, cloudAllowed = false))
            .isEqualTo(Route.Blocked(BlockReason.CloudOff(CloudReason.NoNano)))
    }

    @Test
    fun `3,500 tokens stays on the phone, 3,501 goes to the cloud`() {
        val limit = "x".repeat(MAX_ON_DEVICE_TOKENS * 4 + 3)
        assertThat(chooseRoute(limit, nanoReady = true, cloudAllowed = true)).isEqualTo(Route.OnDevice)
        assertThat(chooseRoute(long, nanoReady = true, cloudAllowed = true)).isEqualTo(Route.Cloud(CloudReason.TooLong))
        assertThat(chooseRoute(long, nanoReady = true, cloudAllowed = false))
            .isEqualTo(Route.Blocked(BlockReason.CloudOff(CloudReason.TooLong)))
    }

    @Test
    fun `no Nano is the reason even when the text is also too long`() {
        assertThat(chooseRoute(long, nanoReady = false, cloudAllowed = true)).isEqualTo(Route.Cloud(CloudReason.NoNano))
    }

    @Test
    fun `fallbackReason sorts ML Kit's error codes as the course does`() {
        assertThat(fallbackReason(NanoErrorCode.BACKGROUND_USE_BLOCKED)).isNull()
        assertThat(fallbackReason(NanoErrorCode.BUSY)).isEqualTo(CloudReason.NanoBusy)
        assertThat(fallbackReason(NanoErrorCode.PER_APP_BATTERY_USE_QUOTA_EXCEEDED)).isEqualTo(CloudReason.NanoQuota)
        assertThat(fallbackReason(NanoErrorCode.REQUEST_TOO_LARGE)).isEqualTo(CloudReason.NanoTooLarge)
        assertThat(fallbackReason(606)).isEqualTo(CloudReason.NanoError(606))
    }

    @Test
    fun `the codes match ML Kit's GenAiException ErrorCode`() {
        // genai-common 1.0.0: BUSY = 9, REQUEST_TOO_LARGE = 12, PER_APP_BATTERY_USE_QUOTA_EXCEEDED = 27, BACKGROUND_USE_BLOCKED = 30.
        assertThat(NanoErrorCode.BUSY).isEqualTo(9)
        assertThat(NanoErrorCode.REQUEST_TOO_LARGE).isEqualTo(12)
        assertThat(NanoErrorCode.PER_APP_BATTERY_USE_QUOTA_EXCEEDED).isEqualTo(27)
        assertThat(NanoErrorCode.BACKGROUND_USE_BLOCKED).isEqualTo(30)
    }

    @Test
    fun `a working Nano streams with the on-device label and never calls the cloud`() = runTest {
        val cloud = FakeCloud()
        val events = summarizeWithFallback(article, FakeNano(), cloud, cloudAllowed = { true }).toList()
        assertThat(events).containsExactly(
            Event.Source(SummarySource.OnDevice),
            Event.Piece("* One\n"),
            Event.Piece("* Two"),
        )
        assertThat(cloud.calls).isEqualTo(0)
    }

    @Test
    fun `a busy Nano resets the text and switches to the cloud`() = runTest {
        val nano = FakeNano().apply { failWith = OnDeviceException(NanoErrorCode.BUSY) }
        val events = summarizeWithFallback(article, nano, FakeCloud(), cloudAllowed = { true }).toList()
        assertThat(events).containsExactly(
            Event.Source(SummarySource.OnDevice),
            Event.Piece("* One\n"),
            Event.Piece("* Two"),
            Event.Reset,
            Event.Source(SummarySource.Cloud(CloudReason.NanoBusy)),
            Event.Piece("* Cloud one\n"),
            Event.Piece("* Cloud two"),
        )
    }

    @Test
    fun `with the cloud off a Nano failure is rethrown`() = runTest {
        val nano = FakeNano().apply { failWith = OnDeviceException(NanoErrorCode.BUSY) }
        val cloud = FakeCloud()
        assertFailure { summarizeWithFallback(article, nano, cloud, cloudAllowed = { false }).toList() }
            .isInstanceOf<OnDeviceException>()
            .prop(OnDeviceException::code).isEqualTo(NanoErrorCode.BUSY)
        assertThat(cloud.calls).isEqualTo(0)
    }

    @Test
    fun `the cloud switch is read when Nano fails, not when the summary starts`() = runTest {
        val nano = FakeNano().apply { failWith = OnDeviceException(NanoErrorCode.BUSY) }
        val cloud = FakeCloud()
        var allowed = true
        val events = summarizeWithFallback(article, nano, cloud, cloudAllowed = { allowed })
        allowed = false
        assertFailure { events.toList() }.isInstanceOf<OnDeviceException>()
        assertThat(cloud.calls).isEqualTo(0)
    }

    @Test
    fun `BACKGROUND_USE_BLOCKED keeps the text on the phone even with the cloud on`() = runTest {
        val nano = FakeNano().apply { failWith = OnDeviceException(NanoErrorCode.BACKGROUND_USE_BLOCKED) }
        val cloud = FakeCloud()
        assertFailure { summarizeWithFallback(article, nano, cloud, cloudAllowed = { true }).toList() }
            .isInstanceOf<OnDeviceException>()
        assertThat(cloud.calls).isEqualTo(0)
    }

    @Test
    fun `a failure that isn't Nano's is not sent to the cloud`() = runTest {
        val nano = FakeNano().apply { failWith = IllegalStateException("bug") }
        val cloud = FakeCloud()
        assertFailure { summarizeWithFallback(article, nano, cloud, cloudAllowed = { true }).toList() }
            .isInstanceOf<IllegalStateException>()
        assertThat(cloud.calls).isEqualTo(0)
    }

    @Test
    fun `bulletsOf drops the markers and empty lines`() {
        assertThat(bulletsOf("* One\n\n- Two\n• Three\n  * Four  ")).containsExactly("One", "Two", "Three", "Four")
        assertThat(bulletsOf("Plain sentence")).containsExactly("Plain sentence")
        assertThat(bulletsOf("")).isEqualTo(emptyList())
    }

    @Test
    fun `bulletsOf hides a marker that has no text yet`() {
        assertThat(bulletsOf("* One\n*")).containsExactly("One")
    }
}

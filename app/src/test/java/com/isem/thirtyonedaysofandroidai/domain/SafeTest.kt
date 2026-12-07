package com.isem.thirtyonedaysofandroidai.domain

import assertk.assertFailure
import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEqualTo
import assertk.assertions.isInstanceOf
import assertk.assertions.prop
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import java.io.IOException
import kotlin.random.Random

@OptIn(ExperimentalCoroutinesApi::class)
class SafeTest {

    /** Throws each item of [failures] in turn, then returns "ok". */
    private class Calls(vararg failures: Throwable) {
        private val left = ArrayDeque(failures.toList())
        var count = 0
        suspend fun call(): String {
            count++
            left.removeFirstOrNull()?.let { throw it }
            return "ok"
        }
    }

    private val busy = AiException(AiError.SERVER_BUSY)

    @Test
    fun `temporary and permanent errors are sorted as the course says`() {
        assertThat(AiError.entries.filter { it.retry })
            .containsExactly(AiError.OFFLINE, AiError.QUOTA, AiError.SERVER_BUSY, AiError.TIMEOUT)
    }

    @Test
    fun `an exception the data layer didn't sort is unknown`() {
        assertThat(IOException("offline").aiError()).isEqualTo(AiError.UNKNOWN)
        assertThat(AiException(AiError.BLOCKED).aiError()).isEqualTo(AiError.BLOCKED)
    }

    @Test
    fun `a temporary error is tried again after 1 s, then 2 s, with up to 250 ms of jitter`() = runTest {
        val calls = Calls(busy, busy)
        val result = withRetry(random = Random(1)) { calls.call() }
        assertThat(result).isEqualTo("ok")
        assertThat(calls.count).isEqualTo(3)
        assertThat(currentTime).isInRange(3_000L, 3_500L)
    }

    @Test
    fun `after 3 tries the last error is thrown`() = runTest {
        val calls = Calls(busy, busy, AiException(AiError.QUOTA))
        assertFailure { withRetry(random = Random(1)) { calls.call() } }
            .isInstanceOf(AiException::class).prop(AiException::error).isEqualTo(AiError.QUOTA)
        assertThat(calls.count).isEqualTo(3)
    }

    @Test
    fun `a permanent error is thrown at once`() = runTest {
        val calls = Calls(AiException(AiError.BLOCKED))
        assertFailure { withRetry { calls.call() } }.isInstanceOf(AiException::class)
        assertThat(calls.count).isEqualTo(1)
        assertThat(currentTime).isEqualTo(0L)
    }

    @Test
    fun `an unsorted error is not retried`() = runTest {
        val calls = Calls(IllegalStateException("boom"))
        assertFailure { withRetry { calls.call() } }.isInstanceOf(IllegalStateException::class)
        assertThat(calls.count).isEqualTo(1)
    }

    @Test
    fun `cancellation is thrown at once`() = runTest {
        val calls = Calls(CancellationException("left the screen"))
        assertFailure { withRetry { calls.call() } }.isInstanceOf(CancellationException::class)
        assertThat(calls.count).isEqualTo(1)
    }

    @Test
    fun `canRetry false stops the retries`() = runTest {
        val calls = Calls(busy)
        assertFailure { withRetry(canRetry = { false }) { calls.call() } }.isInstanceOf(AiException::class)
        assertThat(calls.count).isEqualTo(1)
    }

    @Test
    fun `onRetry hears each wait with its error`() = runTest {
        val heard = mutableListOf<AiError>()
        val calls = Calls(AiException(AiError.OFFLINE), AiException(AiError.TIMEOUT))
        withRetry(onRetry = { heard += it }) { calls.call() }
        assertThat(heard).containsExactly(AiError.OFFLINE, AiError.TIMEOUT)
    }
}

private fun assertk.Assert<Long>.isInRange(from: Long, to: Long) = given { actual ->
    if (actual in from..to) return@given
    assertk.fail("expected $actual to be in $from..$to")
}

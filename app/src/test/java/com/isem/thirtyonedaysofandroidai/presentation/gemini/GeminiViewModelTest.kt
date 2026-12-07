package com.isem.thirtyonedaysofandroidai.presentation.gemini

import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isNull
import assertk.assertions.isTrue
import com.isem.thirtyonedaysofandroidai.domain.AiError
import com.isem.thirtyonedaysofandroidai.domain.AiException
import com.isem.thirtyonedaysofandroidai.domain.FakeConnectivity
import com.isem.thirtyonedaysofandroidai.domain.FakeGeminiClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import kotlin.random.Random
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.TestTimeSource

@OptIn(ExperimentalCoroutinesApi::class)
class GeminiViewModelTest {

    private val client = FakeGeminiClient()
    private val time = TestTimeSource()
    private val network = FakeConnectivity()
    private val main = UnconfinedTestDispatcher()
    private lateinit var viewModel: GeminiViewModel

    private val state get() = viewModel.uiState.value

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(main)
        viewModel = GeminiViewModel(client, network, time, Random(1))
    }

    @AfterEach
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `initial state is idle and empty`() {
        assertThat(state).isEqualTo(GeminiUiState())
    }

    @Test
    fun `blank prompt is ignored`() {
        viewModel.send("   ")

        assertThat(state).isEqualTo(GeminiUiState())
        assertThat(client.countTokensPrompts).isEmpty()
    }

    @Test
    fun `send shows token count and starts streaming before the first chunk`() {
        client.tokens = 11

        viewModel.send("Hi")

        assertThat(state).isEqualTo(GeminiUiState(isStreaming = true, promptTokens = 11))
        assertThat(client.countTokensPrompts).containsExactly("Hi")
        assertThat(client.streamPrompts).containsExactly("Hi")
    }

    @Test
    fun `chunks are appended to the reply in order`() {
        viewModel.send("Hi")

        client.emit("Hel")
        assertThat(state.reply).isEqualTo("Hel")
        client.emit("lo, ")
        client.emit("world")
        assertThat(state.reply).isEqualTo("Hello, world")
        assertThat(state.isStreaming).isTrue()
    }

    @Test
    fun `chunk without text keeps the reply unchanged`() {
        viewModel.send("Hi")
        client.emit("Hello")

        client.emit("")

        assertThat(state.reply).isEqualTo("Hello")
    }

    @Test
    fun `ttft is the time to the first chunk and later chunks do not change it`() {
        viewModel.send("Hi")

        time += 420.milliseconds
        client.emit("A")
        time += 900.milliseconds
        client.emit("B")

        assertThat(state.ttft).isEqualTo(420.milliseconds)
    }

    @Test
    fun `timer starts after countTokens so ttft excludes it`() {
        client.holdCountTokens = true
        viewModel.send("Hi")

        time += 300.milliseconds
        client.releaseCountTokens()
        time += 200.milliseconds
        client.emit("A")

        assertThat(state.ttft).isEqualTo(200.milliseconds)
    }

    @Test
    fun `completed stream records total time and stops streaming`() {
        viewModel.send("Hi")
        time += 400.milliseconds
        client.emit("Done")
        time += 2_400.milliseconds

        client.complete()

        assertThat(state).isEqualTo(
            GeminiUiState(
                reply = "Done",
                promptTokens = 7,
                ttft = 400.milliseconds,
                total = 2_800.milliseconds,
            ),
        )
    }

    @Test
    fun `stream that completes without chunks has total but no ttft`() {
        viewModel.send("Hi")
        time += 150.milliseconds

        client.complete()

        assertThat(state.isStreaming).isFalse()
        assertThat(state.reply).isNull()
        assertThat(state.ttft).isNull()
        assertThat(state.total).isEqualTo(150.milliseconds)
    }

    @Test
    fun `send while streaming is ignored`() {
        viewModel.send("First")
        client.emit("A")

        viewModel.send("Second")

        assertThat(client.countTokensPrompts).containsExactly("First")
        assertThat(state.reply).isEqualTo("A")
        assertThat(state.isStreaming).isTrue()
    }

    @Test
    fun `cancel keeps the partial reply and ignores later chunks`() {
        viewModel.send("Hi")
        time += 500.milliseconds
        client.emit("Partial")

        viewModel.cancel()
        client.emit(" more")

        assertThat(state).isEqualTo(
            GeminiUiState(
                reply = "Partial",
                promptTokens = 7,
                ttft = 500.milliseconds,
                cancelled = true,
            ),
        )
    }

    @Test
    fun `cancel before the first chunk leaves no reply`() {
        viewModel.send("Hi")

        viewModel.cancel()

        assertThat(state).isEqualTo(GeminiUiState(promptTokens = 7, cancelled = true))
    }

    @Test
    fun `cancel while idle does nothing`() {
        viewModel.cancel()

        assertThat(state).isEqualTo(GeminiUiState())
    }

    @Test
    fun `cancel after completion keeps the finished reply`() {
        viewModel.send("Hi")
        client.emit("Done")
        client.complete()
        val finished = state

        viewModel.cancel()

        assertThat(state).isEqualTo(finished)
    }

    @Test
    fun `stream error shows the error and keeps the partial reply`() {
        viewModel.send("Hi")
        client.emit("Part")

        client.fail(IllegalStateException("high demand"))

        assertThat(state.error).isEqualTo(AiError.UNKNOWN)
        assertThat(state.reply).isEqualTo("Part")
        assertThat(state.isStreaming).isFalse()
        assertThat(state.total).isNull()
        assertThat(state.cancelled).isFalse()
    }

    @Test
    fun `countTokens error shows the error and does not start the stream`() {
        client.countTokensError = AiException(AiError.NOT_SET_UP)

        viewModel.send("Hi")

        assertThat(state).isEqualTo(GeminiUiState(error = AiError.NOT_SET_UP))
        assertThat(client.streamPrompts).isEmpty()
    }

    @Test
    fun `new send clears the previous reply, metrics and error`() {
        viewModel.send("First")
        time += 300.milliseconds
        client.emit("Old")
        client.fail(IllegalStateException("boom"))

        viewModel.send("Second")

        assertThat(state).isEqualTo(GeminiUiState(isStreaming = true, promptTokens = 7))
    }

    @Test
    fun `send after cancel starts a fresh stream`() {
        viewModel.send("First")
        client.emit("Old")
        viewModel.cancel()

        viewModel.send("Second")
        client.emit("New")

        assertThat(client.streamPrompts).containsExactly("First", "Second")
        assertThat(state.reply).isEqualTo("New")
        assertThat(state.cancelled).isFalse()
        assertThat(state.isStreaming).isTrue()
    }

    @Test
    fun `offline shows the offline error at once without calling the model`() {
        network.online = false

        viewModel.send("Hi")

        assertThat(state).isEqualTo(GeminiUiState(error = AiError.OFFLINE))
        assertThat(client.countTokensPrompts).isEmpty()
    }

    @Test
    fun `a busy stream with no text yet is tried again by itself`() {
        viewModel.send("Hi")
        client.fail(AiException(AiError.SERVER_BUSY))
        assertThat(state.retrying).isEqualTo(AiError.SERVER_BUSY)
        assertThat(state.isStreaming).isTrue()

        main.scheduler.advanceUntilIdle()
        client.emit("Hello")
        client.complete()

        assertThat(client.streamPrompts).containsExactly("Hi", "Hi")
        assertThat(state.reply).isEqualTo("Hello")
        assertThat(state.retrying).isNull()
        assertThat(state.error).isNull()
    }

    @Test
    fun `a stream that already showed text is not tried again`() {
        viewModel.send("Hi")
        client.emit("Part")
        client.fail(AiException(AiError.SERVER_BUSY))

        assertThat(client.streamPrompts).containsExactly("Hi")
        assertThat(state.error).isEqualTo(AiError.SERVER_BUSY)
        assertThat(state.reply).isEqualTo("Part")
    }

    @Test
    fun `retry sends the last prompt again`() {
        network.online = false
        viewModel.send("Hi")
        network.online = true

        viewModel.retry()
        client.emit("Hello")
        client.complete()

        assertThat(client.streamPrompts).containsExactly("Hi")
        assertThat(state.reply).isEqualTo("Hello")
        assertThat(state.error).isNull()
    }
}

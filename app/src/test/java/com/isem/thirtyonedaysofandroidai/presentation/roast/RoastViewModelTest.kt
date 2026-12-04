package com.isem.thirtyonedaysofandroidai.presentation.roast

import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isNull
import assertk.assertions.isTrue
import com.isem.thirtyonedaysofandroidai.domain.FakeGeminiClient
import com.isem.thirtyonedaysofandroidai.domain.RoastResult
import com.isem.thirtyonedaysofandroidai.domain.Style
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class RoastViewModelTest {

    private val clients = mutableMapOf<Style, FakeGeminiClient>()
    private val created = mutableListOf<Style>()
    private lateinit var viewModel: RoastViewModel

    private val state get() = viewModel.uiState.value

    private fun client(style: Style) = clients.getValue(style)

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        viewModel = RoastViewModel { style ->
            created += style
            FakeGeminiClient().also { clients[style] = it }
        }
    }

    @AfterEach
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `starts with persona and examples`() {
        assertThat(state.style).isEqualTo(Style.EXAMPLES)
        assertThat(created).isEmpty()
    }

    @Test
    fun `sends the code to the model of the selected style`() {
        viewModel.setStyle(Style.PERSONA)
        viewModel.roast("val x = 1")

        assertThat(client(Style.PERSONA).streamPrompts).containsExactly("val x = 1")
        assertThat(state.code).isEqualTo("val x = 1")
        assertThat(state.isStreaming).isTrue()
    }

    @Test
    fun `creates each model once and reuses it`() {
        repeat(2) {
            viewModel.roast("val x = 1")
            client(Style.EXAMPLES).complete()
        }
        viewModel.setStyle(Style.PLAIN)
        viewModel.roast("val y = 2")
        client(Style.PLAIN).complete()
        viewModel.setStyle(Style.EXAMPLES)
        viewModel.roast("val z = 3")

        assertThat(created).containsExactly(Style.EXAMPLES, Style.PLAIN)
        assertThat(client(Style.EXAMPLES).streamPrompts).containsExactly("val x = 1", "val x = 1", "val z = 3")
    }

    @Test
    fun `streams the reply and shows the card once it is done`() {
        viewModel.roast("GlobalScope.launch { loadUsers() }")
        client(Style.EXAMPLES).emit("Roast: Immortal coroutine.\n")
        client(Style.EXAMPLES).emit("Fix: viewModelScope.launch { loadUsers() }\n")

        assertThat(state.reply).isEqualTo("Roast: Immortal coroutine.\nFix: viewModelScope.launch { loadUsers() }\n")
        assertThat(state.card).isNull()

        client(Style.EXAMPLES).emit("Score: 3/10")
        client(Style.EXAMPLES).complete()

        assertThat(state.isStreaming).isFalse()
        assertThat(state.card).isEqualTo(
            RoastResult("Immortal coroutine.", "viewModelScope.launch { loadUsers() }", 3),
        )
    }

    @Test
    fun `a reply without the labels leaves the card empty`() {
        viewModel.roast("hello")
        client(Style.EXAMPLES).emit("Send me code, not small talk.")
        client(Style.EXAMPLES).complete()

        assertThat(state.card).isNull()
        assertThat(state.reply).isEqualTo("Send me code, not small talk.")
    }

    @Test
    fun `an error is shown and stops the stream`() {
        viewModel.roast("val x = 1")
        client(Style.EXAMPLES).fail(IllegalStateException("quota exceeded"))

        assertThat(state.isStreaming).isFalse()
        assertThat(state.error).isEqualTo("quota exceeded")
    }

    @Test
    fun `cancel keeps the text so far and shows no card`() {
        viewModel.roast("val x = 1")
        client(Style.EXAMPLES).emit("Roast: Half")
        viewModel.cancel()

        assertThat(state.isStreaming).isFalse()
        assertThat(state.cancelled).isTrue()
        assertThat(state.reply).isEqualTo("Roast: Half")
        assertThat(state.card).isNull()
    }

    @Test
    fun `blank code is not sent`() {
        viewModel.roast("   ")

        assertThat(created).isEmpty()
        assertThat(state.isStreaming).isFalse()
    }

    @Test
    fun `a second roast is ignored while streaming`() {
        viewModel.roast("val x = 1")
        viewModel.roast("val y = 2")

        assertThat(client(Style.EXAMPLES).streamPrompts).containsExactly("val x = 1")
    }

    @Test
    fun `the style cannot change while streaming`() {
        viewModel.roast("val x = 1")
        viewModel.setStyle(Style.PLAIN)

        assertThat(state.style).isEqualTo(Style.EXAMPLES)
    }

    @Test
    fun `a new roast clears the previous card and error`() {
        viewModel.roast("val x = 1")
        client(Style.EXAMPLES).fail(IllegalStateException("boom"))
        viewModel.roast("val y = 2")

        assertThat(state.error).isNull()
        assertThat(state.card).isNull()
        assertThat(state.reply).isNull()
    }
}

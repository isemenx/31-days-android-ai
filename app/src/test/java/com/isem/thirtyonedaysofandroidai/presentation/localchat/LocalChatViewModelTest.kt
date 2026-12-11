package com.isem.thirtyonedaysofandroidai.presentation.localchat

import androidx.lifecycle.ViewModelStore
import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isNull
import assertk.assertions.isTrue
import com.isem.thirtyonedaysofandroidai.domain.FakeLlm
import com.isem.thirtyonedaysofandroidai.domain.ModelSlot
import com.isem.thirtyonedaysofandroidai.domain.OnDeviceLlm
import com.isem.thirtyonedaysofandroidai.domain.ReplyStats
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File

class LocalChatViewModelTest {

    private val main = UnconfinedTestDispatcher()
    private val llm = FakeLlm()
    private var time = 0L
    private val logs = mutableListOf<String>()
    private val slot = ModelSlot()

    @TempDir
    lateinit var folder: File

    private fun modelFile(exists: Boolean = true) =
        File(folder, "gemma-4-E2B-it.litertlm").apply { if (exists) writeText("model") }

    private fun viewModel(file: File = modelFile()) = LocalChatViewModel(
        llm = llm,
        modelFile = file,
        background = main,
        now = { time },
        slot = slot,
        log = { logs += it },
    )

    private fun loadedViewModel() = viewModel().apply { load() }

    private fun LocalChatViewModel.ask(text: String) {
        onDraftChange(text)
        send()
    }

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(main)
    }

    @AfterEach
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `starts not loaded when the file is there`() {
        val viewModel = viewModel()
        assertThat(viewModel.uiState.value.model).isEqualTo(ModelState.NotLoaded)
        assertThat(llm.loads).isEqualTo(0)
    }

    @Test
    fun `a missing file shows the folder and file name for the adb command without loading`() {
        val file = modelFile(exists = false)
        val viewModel = viewModel(file)
        assertThat(viewModel.uiState.value.model)
            .isEqualTo(ModelState.Missing(folder = folder.path, fileName = "gemma-4-E2B-it.litertlm"))

        viewModel.load()
        assertThat(viewModel.uiState.value.model).isEqualTo(ModelState.Missing(folder.path, "gemma-4-E2B-it.litertlm"))
        assertThat(llm.loads).isEqualTo(0)
    }

    @Test
    fun `check again loads once the file has been copied`() {
        val file = modelFile(exists = false)
        val viewModel = viewModel(file)
        file.writeText("model")

        viewModel.load()

        assertThat(viewModel.uiState.value.model).isEqualTo(ModelState.Loaded("GPU", 3_420))
    }

    @Test
    fun `shows loading while the engine starts, then the backend and the load time`() {
        val gate = CompletableDeferred<Unit>()
        val slow = object : OnDeviceLlm by llm {
            override val backend get() = "CPU"
            override suspend fun load(model: File): Long {
                gate.await()
                return 8_100
            }
        }
        val viewModel = LocalChatViewModel(slow, modelFile(), main, { time })

        viewModel.load()
        assertThat(viewModel.uiState.value.model).isEqualTo(ModelState.Loading)

        gate.complete(Unit)
        assertThat(viewModel.uiState.value.model).isEqualTo(ModelState.Loaded("CPU", 8_100))
    }

    @Test
    fun `loads only once, however often Load is tapped`() {
        val viewModel = loadedViewModel()
        viewModel.load()
        viewModel.load()
        assertThat(llm.loads).isEqualTo(1)
        assertThat(logs).containsExactly("Loaded on GPU in 3420 ms")
    }

    @Test
    fun `out of memory becomes a friendly error, and Load can try again`() {
        llm.loadError = OutOfMemoryError()
        val viewModel = viewModel()

        viewModel.load()
        assertThat(viewModel.uiState.value.model).isEqualTo(ModelState.Failed(LoadError.OUT_OF_MEMORY))

        llm.loadError = null
        viewModel.load()
        assertThat(viewModel.uiState.value.model).isEqualTo(ModelState.Loaded("GPU", 3_420))
        assertThat(llm.loads).isEqualTo(2)
    }

    @Test
    fun `a load failure on both backends becomes a friendly error, not a crash`() {
        llm.loadError = IllegalStateException("The model didn't load on the GPU or the CPU")
        val viewModel = viewModel()

        viewModel.load()

        assertThat(viewModel.uiState.value.model).isEqualTo(ModelState.Failed(LoadError.LOAD_FAILED))
    }

    @Test
    fun `nothing is sent before the model is loaded`() {
        val viewModel = viewModel()
        viewModel.ask("Hi")
        assertThat(viewModel.uiState.value.messages).isEmpty()
    }

    @Test
    fun `a reply streams in under the question and gets its timing when done`() {
        val pieces = Channel<String>(Channel.UNLIMITED)
        llm.reply = { pieces.receiveAsFlow() }
        val viewModel = loadedViewModel()

        time = 1_000
        viewModel.ask("  What is a Flow?  ")
        val sending = viewModel.uiState.value
        assertThat(sending.isStreaming).isTrue()
        assertThat(sending.draft).isEqualTo("")
        assertThat(sending.messages.map { it.fromUser to it.text }).containsExactly(true to "What is a Flow?", false to "")

        time = 1_640
        pieces.trySend("A cold ")
        assertThat(viewModel.uiState.value.messages.last().text).isEqualTo("A cold ")

        time = 2_640
        pieces.trySend("stream.")
        pieces.close()

        val done = viewModel.uiState.value
        assertThat(done.isStreaming).isFalse()
        assertThat(done.messages.last().text).isEqualTo("A cold stream.")
        // 14 characters = 3.5 tokens in 1 s.
        assertThat(done.messages.last().stats).isEqualTo(ReplyStats(firstTokenMs = 640, tokensPerSecond = 3.5))
    }

    @Test
    fun `Send is off while a reply streams`() {
        llm.reply = { flow { awaitCancellation() } }
        val viewModel = loadedViewModel()
        viewModel.ask("One")

        viewModel.onDraftChange("Two")
        assertThat(viewModel.uiState.value.canSend).isFalse()
        viewModel.send()

        assertThat(viewModel.uiState.value.messages.size).isEqualTo(2)
    }

    @Test
    fun `Stop keeps what arrived and marks the reply as stopped`() {
        llm.reply = { flow { emit("Half an an"); awaitCancellation() } }
        val viewModel = loadedViewModel()
        viewModel.ask("Explain coroutines")

        viewModel.stop()

        val reply = viewModel.uiState.value.messages.last()
        assertThat(reply.text).isEqualTo("Half an an")
        assertThat(reply.end).isEqualTo(ReplyEnd.STOPPED)
        assertThat(reply.stats).isNull()
        assertThat(viewModel.uiState.value.isStreaming).isFalse()
    }

    @Test
    fun `a reply that fails keeps the chat and says so`() {
        llm.reply = { flow { emit("Partly"); throw IllegalStateException("engine busy") } }
        val viewModel = loadedViewModel()

        viewModel.ask("Hi")

        val reply = viewModel.uiState.value.messages.last()
        assertThat(reply.end).isEqualTo(ReplyEnd.FAILED)
        assertThat(reply.text).isEqualTo("Partly")
        assertThat(viewModel.uiState.value.isStreaming).isFalse()
    }

    @Test
    fun `running out of memory during a reply is its own message`() {
        llm.reply = { flow { throw OutOfMemoryError() } }
        val viewModel = loadedViewModel()

        viewModel.ask("Hi")

        assertThat(viewModel.uiState.value.messages.last().end).isEqualTo(ReplyEnd.OUT_OF_MEMORY)
    }

    @Test
    fun `New chat clears the list and starts a conversation without reloading`() {
        llm.reply = { flow { emit("Sure.") } }
        val viewModel = loadedViewModel()
        viewModel.ask("Hi")

        viewModel.newChat()

        assertThat(viewModel.uiState.value.messages).isEmpty()
        assertThat(llm.newChats).isEqualTo(1)
        assertThat(llm.loads).isEqualTo(1)
        assertThat(viewModel.uiState.value.model).isEqualTo(ModelState.Loaded("GPU", 3_420))
    }

    @Test
    fun `New chat stops a streaming reply first`() {
        llm.reply = { flow { emit("Long"); awaitCancellation() } }
        val viewModel = loadedViewModel()
        viewModel.ask("Hi")

        viewModel.newChat()

        assertThat(viewModel.uiState.value.isStreaming).isFalse()
        assertThat(viewModel.uiState.value.messages).isEmpty()
        assertThat(llm.newChats).isEqualTo(1)
    }

    @Test
    fun `New chat does nothing before the model is loaded`() {
        val viewModel = viewModel()
        viewModel.newChat()
        assertThat(llm.newChats).isEqualTo(0)
    }

    @Test
    fun `a double tap on New chat starts one conversation, not two`() {
        val slow = StandardTestDispatcher(main.scheduler)
        val viewModel = LocalChatViewModel(llm, modelFile(), slow, { time })
        viewModel.load()
        slow.scheduler.runCurrent()
        llm.reply = { flow { emit("Sure.") } }
        viewModel.ask("Hi")

        viewModel.newChat()
        viewModel.newChat()
        slow.scheduler.runCurrent()

        assertThat(llm.newChats).isEqualTo(1)
        assertThat(viewModel.uiState.value.messages).isEmpty()
    }

    @Test
    fun `clearing the view model during a load closes the engine only once the load is done`() {
        val gate = CompletableDeferred<Unit>()
        var closed = false
        val slow = object : OnDeviceLlm by llm {
            // Like Engine.initialize(), which blocks a thread and can't be cancelled.
            override suspend fun load(model: File): Long {
                withContext(NonCancellable) { gate.await() }
                return 2_600
            }
            override fun close() {
                closed = true
            }
        }
        val viewModel = LocalChatViewModel(slow, modelFile(), main, { time })
        viewModel.load()

        ViewModelStore().apply { put("local", viewModel) }.clear()
        assertThat(closed).isFalse()

        gate.complete(Unit)
        assertThat(closed).isTrue()
    }

    @Test
    fun `clearing the view model closes the engine`() {
        val viewModel = loadedViewModel()
        ViewModelStore().apply { put("local", viewModel) }.clear()
        assertThat(llm.closed).isTrue()
    }

    @Test
    fun `the timing reads whole tokens a second from ten up`() {
        assertThat(speedText(24.3)).isEqualTo("24")
        assertThat(speedText(9.96)).isEqualTo("10.0")
        assertThat(speedText(3.54)).isEqualTo("3.5")
        assertThat(speedText(0.0)).isEqualTo("0.0")
    }

    @Test
    fun `the model bench taking the slot closes the chat's model and asks for Load again`() = kotlinx.coroutines.test.runTest(main) {
        val viewModel = loadedViewModel()
        viewModel.ask("Hi")

        slot.take("bench") {}

        assertThat(llm.closed).isEqualTo(true)
        assertThat(viewModel.uiState.value.model).isEqualTo(ModelState.Released)
        assertThat(viewModel.uiState.value.messages).isEqualTo(emptyList())
        assertThat(logs.last()).isEqualTo("Closed for the model bench")

        viewModel.load()
        assertThat(llm.loads).isEqualTo(2)
        assertThat(viewModel.uiState.value.model).isEqualTo(ModelState.Loaded("GPU", 3_420))
    }

    @Test
    fun `loading the chat asks whoever holds the slot to let its model go first`() {
        val released = mutableListOf<String>()
        kotlinx.coroutines.test.runTest(main) { slot.take("bench") { released += "bench" } }

        loadedViewModel()

        assertThat(released).isEqualTo(listOf("bench"))
    }
}

package com.isem.thirtyonedaysofandroidai.data

import android.content.Context
import android.os.SystemClock
import android.util.Log
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.Conversation
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.Message
import com.google.ai.edge.litertlm.SamplerConfig
import com.isem.thirtyonedaysofandroidai.domain.OnDeviceLlm
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withContext
import java.io.File

const val LOCAL_TAG = "LocalLlm"

/** The model file: the app's own external files folder, so `adb push` needs no permission (Day 12 downloads it). */
fun localModelFile(context: Context): File = File(context.getExternalFilesDir(null), "gemma.litertlm")

/** The course's `LocalLlm`: one LiteRT-LM engine, loaded once, and one conversation at a time. */
class LocalLlm(private val context: Context) : OnDeviceLlm {
    private var engine: Engine? = null
    private var chat: Conversation? = null

    // Day 10 finding: after cancelProcess() (Stop) the same conversation never answers again. So the
    // app keeps the finished turns itself and, after a Stop or an error, starts a new conversation on
    // the same engine with them as initialMessages: the model keeps the context and isn't reloaded.
    private val history = mutableListOf<Message>()
    private var needsFreshConversation = false
    override var backend = "none"
        private set

    /** Loads the model once: GPU first, then CPU. Returns the load time in ms. */
    override suspend fun load(model: File): Long = withContext(Dispatchers.IO) {
        require(model.exists()) { "No model at ${model.path}" }
        val start = SystemClock.elapsedRealtime()
        for ((name, choice) in listOf("GPU" to Backend.GPU(), "CPU" to Backend.CPU())) {
            val candidate = Engine(
                EngineConfig(modelPath = model.path, backend = choice, cacheDir = context.cacheDir.path)
            )
            try {
                candidate.initialize()
                engine = candidate
                backend = name
                break
            } catch (e: Exception) {
                Log.w(LOCAL_TAG, "$name backend failed: ${e.message}")
                runCatching { candidate.close() }
            }
        }
        checkNotNull(engine) { "The model didn't load on the GPU or the CPU" }
        newChat()
        SystemClock.elapsedRealtime() - start
    }

    /** Forgets the chat history. The model stays loaded. */
    override fun newChat() {
        history.clear()
        needsFreshConversation = false
        startConversation(emptyList())
    }

    private fun startConversation(initialMessages: List<Message>) {
        chat?.close()
        chat = checkNotNull(engine).createConversation(
            ConversationConfig(
                systemInstruction = Contents.of(
                    "You are a helpful assistant for Android developers. Answer in at most five sentences."
                ),
                initialMessages = initialMessages,
                samplerConfig = SamplerConfig(topK = 40, topP = 0.95, temperature = 0.7),
            )
        )
    }

    /**
     * Streams the reply, piece by piece. Stop cancels the collector; [Conversation.cancelProcess]
     * then stops the native generation, and the next message gets a fresh conversation with the
     * history so far, including the part of the reply that arrived before Stop.
     */
    override fun send(text: String): Flow<String> = flow {
        if (needsFreshConversation) {
            startConversation(history.toList())
            needsFreshConversation = false
        }
        val conversation = checkNotNull(chat)
        val reply = StringBuilder()
        var finished = false
        try {
            conversation.sendMessageAsync(text).collect { message ->
                val piece = message.toString()
                reply.append(piece)
                emit(piece)
            }
            finished = true
        } finally {
            // An empty reply leaves no turn at all, so the history never has two user turns in a row.
            if (reply.isNotEmpty()) history += listOf(Message.user(text), Message.model(reply.toString()))
            if (!finished) {
                runCatching { conversation.cancelProcess() }
                needsFreshConversation = true
            }
        }
    }.flowOn(Dispatchers.IO)

    override fun close() {
        chat?.close()
        engine?.close()
        chat = null
        engine = null
        history.clear()
        backend = "none"
    }
}

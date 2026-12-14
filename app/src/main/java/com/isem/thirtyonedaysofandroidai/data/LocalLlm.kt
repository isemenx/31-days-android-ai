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
import com.isem.thirtyonedaysofandroidai.domain.Sampling
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withContext
import java.io.File

const val LOCAL_TAG = "LocalLlm"

/** Day 10's chat: some variety, and the assistant's instruction. */
val CHAT = SamplerConfig(topK = 40, topP = 0.95, temperature = 0.7)

/** Day 11's bench: always the top token, so a question gives the same reply every time. */
val GREEDY = SamplerConfig(topK = 1, topP = 1.0, temperature = 0.1)

private const val CHAT_INSTRUCTION = "You are a helpful assistant for Android developers. Answer in at most five sentences."
/** Day 14: Gemma 4 E2B's context, prompt + reply, that the router plans for. The model supports up to 32k. */
private const val MAX_TOKENS = 4096
private const val BENCH_INSTRUCTION = "Answer briefly and exactly as asked."

/** The course's `LocalLlm`: one LiteRT-LM engine, loaded once, and one conversation at a time. */
class LocalLlm(private val context: Context) : OnDeviceLlm {
    private var engine: Engine? = null
    private var chat: Conversation? = null

    // Day 10 finding: after cancelProcess() (Stop) the same conversation never answers again. So the
    // app keeps the finished turns itself and, after a Stop or an error, starts a new conversation on
    // the same engine with them as initialMessages: the model keeps the context and isn't reloaded.
    private val history = mutableListOf<Message>()
    private var needsFreshConversation = false
    private var sampling = Sampling.CHAT
    override var backend = "none"
        private set

    /** Loads the model once: GPU first, then CPU. Returns the load time in ms. */
    override suspend fun load(model: File): Long = withContext(Dispatchers.IO) {
        require(model.exists()) { "No model at ${model.path}" }
        val start = SystemClock.elapsedRealtime()
        for ((name, choice) in listOf("GPU" to Backend.GPU(), "CPU" to Backend.CPU())) {
            val candidate = Engine(
                EngineConfig(
                    modelPath = model.path,
                    backend = choice,
                    // Day 14: an explicit context for Gemma 4 E2B, so the router knows what fits
                    // (RoutingRules). Other files (Day 11's 1B) keep the context they were built with.
                    maxNumTokens = MAX_TOKENS.takeIf { model.name == MODEL.fileName },
                    cacheDir = context.cacheDir.path,
                ),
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

    /** Forgets the chat history. The model stays loaded. The chat keeps Day 10's instruction; the bench gets the course's. */
    override fun newChat(sampling: Sampling) {
        this.sampling = sampling
        history.clear()
        needsFreshConversation = false
        startConversation(emptyList())
    }

    private fun startConversation(initialMessages: List<Message>) {
        chat?.close()
        chat = checkNotNull(engine).createConversation(
            ConversationConfig(
                systemInstruction = Contents.of(if (sampling == Sampling.GREEDY) BENCH_INSTRUCTION else CHAT_INSTRUCTION),
                initialMessages = initialMessages,
                samplerConfig = if (sampling == Sampling.GREEDY) GREEDY else CHAT,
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

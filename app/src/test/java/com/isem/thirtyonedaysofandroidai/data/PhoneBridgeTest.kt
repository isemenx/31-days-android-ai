package com.isem.thirtyonedaysofandroidai.data

import assertk.assertThat
import assertk.assertions.contains
import assertk.assertions.containsExactly
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import com.isem.thirtyonedaysofandroidai.domain.ToolCall
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.junit.jupiter.api.Test
import java.io.IOException
import java.util.concurrent.CopyOnWriteArrayList

/** The voice server's three doors, played by an OkHttp interceptor: no network, no server. */
class PhoneBridgeTest {

    /** Answers `/next` from [nexts] in order (then 204 forever), records every `/result` body. */
    private class FakeServer(vararg nexts: (Request) -> Response) : Interceptor {
        private val queue = ArrayDeque(nexts.toList())
        val results = CopyOnWriteArrayList<JsonObject>()
        val paths = CopyOnWriteArrayList<String>()

        override fun intercept(chain: Interceptor.Chain): Response {
            val request = chain.request()
            val path = request.url.encodedPath
            paths += path
            return when {
                path.endsWith("/next") -> (synchronized(queue) { queue.removeFirstOrNull() } ?: status(204))(request)
                path.endsWith("/result") -> {
                    val body = Buffer().also { request.body!!.writeTo(it) }.readUtf8()
                    results += Json.parseToJsonElement(body).jsonObject
                    call("""{"ok":true}""")(request)
                }
                else -> error("unexpected $path")
            }
        }

        companion object {
            fun call(json: String): (Request) -> Response = { request ->
                Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                    .body(json.toResponseBody("application/json".toMediaType())).build()
            }

            fun status(code: Int): (Request) -> Response = { request ->
                Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(code).message("status")
                    .body("".toResponseBody()).build()
            }

            fun offline(): (Request) -> Response = { throw IOException("no network") }
        }
    }

    private fun bridge(server: FakeServer) = PhoneBridge(
        server = "https://voice.example",
        http = OkHttpClient.Builder().addInterceptor(server).build(),
        retryMs = 10,
    )

    /** Serves until [done] says so, at most 5 s. */
    private fun serve(server: FakeServer, done: () -> Boolean, run: suspend (ToolCall, Long) -> JsonObject) =
        runBlocking(Dispatchers.IO) {
            withTimeout(5_000) {
                val job = launch { bridge(server).serve("chan-1", run) }
                while (!done()) delay(5)
                job.cancelAndJoin()
            }
        }

    @Test
    fun `a call is run with its time left and the result goes back with its id`() {
        val server = FakeServer(
            FakeServer.call("""{"id":"c1","name":"createTask","args":{"title":"Call the plumber"},"msLeft":45000}"""),
        )
        val seen = mutableListOf<Pair<ToolCall, Long>>()
        serve(server, done = { server.results.isNotEmpty() }) { call, msLeft ->
            seen += call to msLeft
            buildJsonObject { put("status", "created") }
        }
        val (call, msLeft) = seen.single()
        assertThat(call.name).isEqualTo("createTask")
        assertThat(call.id).isEqualTo("c1")
        assertThat(call.args["title"]!!.jsonPrimitive.content).isEqualTo("Call the plumber")
        assertThat(msLeft).isEqualTo(45_000L)
        val posted = server.results.single()
        assertThat(posted["id"]!!.jsonPrimitive.content).isEqualTo("c1")
        assertThat(posted["result"].toString()).contains("created")
        assertThat(server.paths.first()).isEqualTo("/v1/phone/chan-1/next")
    }

    @Test
    fun `nothing to do (204), a server error and no network all just ask again`() {
        val server = FakeServer(
            FakeServer.status(503),
            FakeServer.offline(),
            FakeServer.call("""{"id":"c2","name":"listTasks","args":{},"msLeft":1000}"""),
        )
        val ran = mutableListOf<String>()
        serve(server, done = { server.results.isNotEmpty() }) { call, _ ->
            ran += call.name
            buildJsonObject { put("tasks", "[]") }
        }
        assertThat(ran).containsExactly("listTasks")
    }

    @Test
    fun `a call with a missing field is skipped, never run`() {
        val server = FakeServer(
            FakeServer.call("""{"id":"c3","name":"createTask","args":{}}"""), // no msLeft
            FakeServer.call("""{"name":"createTask","args":{},"msLeft":1000}"""), // no id
            FakeServer.call("""{"id":"c4","name":"listTasks","args":{},"msLeft":1000}"""),
        )
        val ran = mutableListOf<String?>()
        serve(server, done = { server.results.isNotEmpty() }) { call, _ ->
            ran += call.id
            JsonObject(emptyMap())
        }
        assertThat(ran).containsExactly("c4")
        assertThat(server.results.map { it["id"]!!.jsonPrimitive.content }).containsExactly("c4")
    }

    @Test
    fun `cancelling stops asking`() {
        val server = FakeServer()
        var polls = 0
        serve(server, done = { ++polls > 3 }) { _, _ -> JsonObject(emptyMap()) }
        val before = server.paths.size
        Thread.sleep(50)
        assertThat(server.paths.size).isEqualTo(before)
        assertThat(server.results).isEmpty()
    }
}

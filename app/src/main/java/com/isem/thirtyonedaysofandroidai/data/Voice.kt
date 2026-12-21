package com.isem.thirtyonedaysofandroidai.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
import com.isem.thirtyonedaysofandroidai.domain.ToolBridge
import com.isem.thirtyonedaysofandroidai.domain.ToolCall
import com.isem.thirtyonedaysofandroidai.domain.VoiceConsentStore
import com.isem.thirtyonedaysofandroidai.domain.VoiceRoute
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

const val TALK_TAG = "Talk"

private val Context.voiceSettings by preferencesDataStore(name = "voice")

private fun key(route: VoiceRoute) = booleanPreferencesKey("agreed_${route.name.lowercase()}")

class DataStoreVoiceConsentStore(private val context: Context) : VoiceConsentStore {
    override fun agreed(route: VoiceRoute): Flow<Boolean> = context.voiceSettings.data.map { it[key(route)] ?: false }

    override suspend fun agree(route: VoiceRoute) {
        context.voiceSettings.edit { it[key(route)] = true }
    }
}

class PhoneBridge(
    private val server: String,
    private val http: OkHttpClient = OkHttpClient.Builder().readTimeout(40, TimeUnit.SECONDS).build(),
    private val log: (String) -> Unit = {},
    private val retryMs: Long = 2_000,
) : ToolBridge {

    override suspend fun serve(channel: String, run: suspend (call: ToolCall, msLeft: Long) -> JsonObject) {
        val base = "$server/v1/phone/$channel"
        log("Bridge: serving")
        while (currentCoroutineContext().isActive) {
            try {
                val call = http.ask(Request.Builder().url("$base/next").build()) ?: continue
                val id = call["id"]?.jsonPrimitive?.contentOrNull ?: continue
                val name = call["name"]?.jsonPrimitive?.contentOrNull ?: continue
                val args = (call["args"] as? JsonObject).orEmpty()
                val msLeft = call["msLeft"]?.jsonPrimitive?.longOrNull ?: continue
                val result = run(ToolCall(name, args, id), msLeft)
                log("Bridge: $name -> " + if ("error" in result) "error" else "ok")
                val body = buildJsonObject { put("id", id); put("result", result) }.toString()
                http.ask(Request.Builder().url("$base/result").post(body.toRequestBody(JSON)).build())
            } catch (e: IOException) {
                log("Bridge: ${e::class.simpleName}, trying again in $retryMs ms")
                delay(retryMs) // no network or the server restarted: try again
            }
        }
    }

    private companion object {
        val JSON = "application/json".toMediaType()
    }
}

/** Returns the JSON, or null when there is nothing (204). Cancelling stops the request. */
private suspend fun OkHttpClient.ask(request: Request): JsonObject? = suspendCancellableCoroutine { wait ->
    val call = newCall(request)
    wait.invokeOnCancellation { call.cancel() }
    call.enqueue(object : Callback {
        override fun onFailure(call: Call, e: IOException) = wait.resumeWithException(e)
        override fun onResponse(call: Call, response: Response) = try {
            val json = response.use {
                if (!it.isSuccessful) throw IOException("Server said ${it.code}")
                if (it.code == 204) null else Json.parseToJsonElement(it.body!!.string()).jsonObject
            }
            wait.resume(json)
        } catch (e: Exception) {
            wait.resumeWithException(if (e is IOException) e else IOException(e))
        }
    })
}

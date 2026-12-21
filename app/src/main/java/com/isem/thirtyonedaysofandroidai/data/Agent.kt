package com.isem.thirtyonedaysofandroidai.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.isem.thirtyonedaysofandroidai.domain.FactStore
import com.isem.thirtyonedaysofandroidai.domain.withFact
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray

// Day 20 "Agents": the agent's small memory on the phone. The loop itself is pure Kotlin in domain/Agent.kt.

const val AGENT_TAG = "Agent"

private val Context.agentSettings by preferencesDataStore(name = "agent")
private val FACTS_KEY = stringPreferencesKey("facts")

/** The facts as one JSON array of strings in DataStore file `agent`, newest last. */
class DataStoreFactStore(private val context: Context) : FactStore {
    override val facts: Flow<List<String>> = context.agentSettings.data.map { decodeFacts(it[FACTS_KEY]) }

    override suspend fun add(fact: String) = change { withFact(it, fact) }

    override suspend fun forget(fact: String) = change { it - fact }

    override suspend fun forgetAll() = change { emptyList() }

    private suspend fun change(block: (List<String>) -> List<String>) {
        context.agentSettings.edit { it[FACTS_KEY] = encodeFacts(block(decodeFacts(it[FACTS_KEY]))) }
    }
}

internal fun encodeFacts(facts: List<String>): String = JsonArray(facts.map(::JsonPrimitive)).toString()

/** A broken value counts as no facts rather than a crash. */
internal fun decodeFacts(json: String?): List<String> =
    runCatching { Json.parseToJsonElement(json ?: "[]").jsonArray.mapNotNull { (it as? JsonPrimitive)?.contentOrNull } }
        .getOrDefault(emptyList())

package com.isem.thirtyonedaysofandroidai.data

import android.content.Context
import android.os.Build
import android.os.PowerManager
import com.google.firebase.ai.type.generationConfig
import com.isem.thirtyonedaysofandroidai.domain.InferenceEngine
import com.isem.thirtyonedaysofandroidai.domain.Where
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map

const val HARNESS_TAG = "Harness"

/**
 * The course's `CloudEngine`: Firebase AI Logic (Day 9) with a low temperature and a 512-token
 * reply limit. Built with Day 7's `safeModel()`, so it gets the same safety settings and 30 s
 * timeout as every other cloud call, and its failures come out as `AiException` (OFFLINE, QUOTA…).
 */
class CloudEngine : InferenceEngine {
    // The same name safeModel() reads, so the debug override (Day 7) shows here too.
    private val modelId = modelName()
    private val model = safeModel(
        generationConfig = generationConfig {
            temperature = 0.1f
            maxOutputTokens = 512
        },
    )
    override val name get() = "Cloud · $modelId"
    override val where = Where.CLOUD
    override suspend fun prepare() = Unit
    override fun generate(prompt: String): Flow<String> =
        model.generateContentStream(prompt)
            .map { it.text.orEmpty() }
            .catch { throw it.toAiException() }

    override fun close() = Unit
}

/**
 * `PowerManager.currentThermalStatus`: 0 none, 1 light, 2 moderate, 3 severe and up. The call exists
 * from Android 10; minSdk is 26, so older phones report 0 instead of crashing (/verify, Day 14).
 */
fun thermalStatus(context: Context): Int =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        context.getSystemService(PowerManager::class.java).currentThermalStatus
    } else {
        PowerManager.THERMAL_STATUS_NONE
    }

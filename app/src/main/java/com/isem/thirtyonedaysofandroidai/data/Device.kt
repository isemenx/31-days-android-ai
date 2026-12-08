package com.isem.thirtyonedaysofandroidai.data

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import android.os.StatFs
import android.util.Log
import com.google.mlkit.genai.common.FeatureStatus
import com.google.mlkit.genai.summarization.Summarization
import com.google.mlkit.genai.summarization.SummarizerOptions
import com.isem.thirtyonedaysofandroidai.domain.DeviceFacts
import com.isem.thirtyonedaysofandroidai.domain.DeviceInfo
import com.isem.thirtyonedaysofandroidai.domain.NanoChecker
import com.isem.thirtyonedaysofandroidai.domain.NanoStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.guava.await

const val DEVICE_TAG = "Device"

/** From the course: RAM, storage and the chip name. GB here is 10^9 bytes, as phones are sold. */
fun readDeviceFacts(context: Context): DeviceFacts {
    val am = context.getSystemService(ActivityManager::class.java)
    val mem = ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }
    val gb = 1_000_000_000.0
    return DeviceFacts(
        name = "${Build.MANUFACTURER} ${Build.MODEL}",
        chip = if (Build.VERSION.SDK_INT >= 31) "${Build.SOC_MANUFACTURER} ${Build.SOC_MODEL}" else "Unknown",
        android = Build.VERSION.SDK_INT,
        totalRamGb = mem.totalMem / gb,
        freeRamGb = mem.availMem / gb,
        freeStorageGb = StatFs(context.filesDir.path).availableBytes / gb,
        lowRam = am.isLowRamDevice,
    )
}

/**
 * From the course: asks AICore whether this phone can run Gemini Nano for summarization.
 * checkFeatureStatus() only reports; it doesn't start a download. Any failure (no AICore, an old
 * phone, an emulator) counts as UNAVAILABLE, which is what the app must handle anyway.
 */
suspend fun checkNano(context: Context): NanoStatus {
    val summarizer = Summarization.getClient(
        SummarizerOptions.builder(context)
            .setInputType(SummarizerOptions.InputType.ARTICLE)
            .setOutputType(SummarizerOptions.OutputType.ONE_BULLET)
            .setLanguage(SummarizerOptions.Language.ENGLISH)
            .build()
    )
    return try {
        when (summarizer.checkFeatureStatus().await()) {
            FeatureStatus.AVAILABLE -> NanoStatus.AVAILABLE
            FeatureStatus.DOWNLOADABLE -> NanoStatus.DOWNLOADABLE
            FeatureStatus.DOWNLOADING -> NanoStatus.DOWNLOADING
            else -> NanoStatus.UNAVAILABLE
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.d(DEVICE_TAG, "checkFeatureStatus failed: $e")
        NanoStatus.UNAVAILABLE
    } finally {
        summarizer.close()
    }
}

class AndroidDeviceInfo(private val context: Context) : DeviceInfo {
    override fun read(): DeviceFacts = readDeviceFacts(context)
}

class MlKitNanoChecker(private val context: Context) : NanoChecker {
    override suspend fun check(): NanoStatus = checkNano(context)
}

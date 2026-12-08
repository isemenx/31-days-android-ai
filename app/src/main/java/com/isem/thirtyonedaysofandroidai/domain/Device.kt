package com.isem.thirtyonedaysofandroidai.domain

// Day 8, "Can my phone run AI?". The course's Device.kt, split by layer: the facts, the Nano
// status and the fit rule live here; reading them from Android and asking AICore is in data/Device.kt.

/** What decides which models fit: RAM and storage. The chip name (Android 12+) says what hardware it is. */
data class DeviceFacts(
    val name: String,
    val chip: String,
    val android: Int,
    val totalRamGb: Double,
    val freeRamGb: Double,
    val freeStorageGb: Double,
    val lowRam: Boolean,
)

/** What AICore says about Gemini Nano on this phone. The words for each are in strings.xml (`nano_*`). */
enum class NanoStatus { AVAILABLE, DOWNLOADABLE, DOWNLOADING, UNAVAILABLE }

/** Reads [DeviceFacts]; blocking (StatFs), so call it off the main thread. */
fun interface DeviceInfo {
    fun read(): DeviceFacts
}

/** Asks AICore about Gemini Nano. Only reports: it never starts a download. */
fun interface NanoChecker {
    suspend fun check(): NanoStatus
}

/** A real .litertlm file from Google's LiteRT-LM model list, with the decode speed Google measured. */
data class LocalModel(val name: String, val fileGb: Double, val measured: String)

val catalogue = listOf(
    LocalModel("FunctionGemma 270M", 0.29, "not published"),
    LocalModel("Gemma 3 1B", 1.0, "33 tokens/s, Galaxy S24 Ultra CPU"),
    LocalModel("Gemma 4 E2B", 2.58, "47 tokens/s, Galaxy S26 Ultra CPU"),
    LocalModel("Gemma 4 E4B", 3.65, "18 tokens/s, Galaxy S26 Ultra CPU"),
)

enum class Fit { FITS, TIGHT, NO_ROOM }

/**
 * A rule of thumb: weights + KV cache + engine ≈ 1.3 × the file, and one app should stay within
 * about a third of the phone's RAM. The download needs the file plus 20% of free storage.
 */
fun fitOf(model: LocalModel, device: DeviceFacts): Fit {
    if (model.fileGb * 1.2 > device.freeStorageGb) return Fit.NO_ROOM
    val needGb = model.fileGb * 1.3
    return when {
        device.lowRam -> Fit.NO_ROOM
        needGb <= device.totalRamGb * 0.35 -> Fit.FITS
        needGb <= device.totalRamGb * 0.5 -> Fit.TIGHT
        else -> Fit.NO_ROOM
    }
}

/** The biggest model in [models] that gets [fit] on [device], or null if none does. */
fun biggestWith(fit: Fit, device: DeviceFacts, models: List<LocalModel> = catalogue): LocalModel? =
    models.filter { fitOf(it, device) == fit }.maxByOrNull { it.fileGb }

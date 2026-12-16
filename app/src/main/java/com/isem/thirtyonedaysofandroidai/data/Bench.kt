package com.isem.thirtyonedaysofandroidai.data

import android.content.Context
import android.os.Debug
import com.isem.thirtyonedaysofandroidai.domain.EMBEDDING_FILE_NAME
import com.isem.thirtyonedaysofandroidai.domain.ModelFile
import java.io.File

const val BENCH_TAG = "Bench"

/** The folder Day 10's model is pushed to, where the bench looks for every .litertlm file. */
fun modelsFolder(context: Context): File = checkNotNull(context.getExternalFilesDir(null)) { "No external files folder" }

/**
 * The course's list: every .litertlm file in [folder], the smallest first. Day 16's embedding model
 * lives in the same folder but can't chat, so it is left out.
 */
fun findModelFiles(folder: File): List<ModelFile> =
    folder.listFiles { f -> f.extension == "litertlm" && f.name != EMBEDDING_FILE_NAME }.orEmpty()
        .sortedBy { it.length() }
        .map { ModelFile(it, it.length()) }

/**
 * The app's memory (PSS) in MiB, as the course measures it. Memory the GPU driver holds for the
 * model may not show here, so a GPU load can look smaller than it is.
 */
fun pssMb(): Int = Debug.MemoryInfo().also { Debug.getMemoryInfo(it) }.totalPss / 1024

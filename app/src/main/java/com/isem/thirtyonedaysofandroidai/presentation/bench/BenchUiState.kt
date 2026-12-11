package com.isem.thirtyonedaysofandroidai.presentation.bench

import com.isem.thirtyonedaysofandroidai.domain.Bench
import com.isem.thirtyonedaysofandroidai.domain.BenchRow
import com.isem.thirtyonedaysofandroidai.domain.BenchStep
import com.isem.thirtyonedaysofandroidai.domain.ModelFile
import com.isem.thirtyonedaysofandroidai.domain.SizeTradeOff
import com.isem.thirtyonedaysofandroidai.domain.bestOf
import com.isem.thirtyonedaysofandroidai.domain.tradeOff

/** A model file found in the folder, and whether the next run benches it. */
data class BenchFile(val model: ModelFile, val checked: Boolean = true)

enum class BenchError {
    /** The phone ran out of memory, while loading or answering. */
    OUT_OF_MEMORY,

    /** The model didn't load on the GPU or the CPU. */
    LOAD_FAILED,

    /** It loaded, then a reply failed. */
    FAILED,
}

/** One column of the results table. */
sealed interface BenchColumn {
    val name: String
    val fileMb: Long

    data class Done(val bench: Bench) : BenchColumn {
        override val name get() = bench.name
        override val fileMb get() = bench.fileMb
    }

    data class Failed(override val name: String, override val fileMb: Long, val error: BenchError) : BenchColumn
}

/** The model being benched and where it is. */
data class BenchProgress(val name: String, val step: BenchStep)

data class BenchUiState(
    /** Where `adb push` puts the files. */
    val folder: String = "",
    val files: List<BenchFile> = emptyList(),
    /** False until the folder has been read once, so the adb hint doesn't flash on start. */
    val scanned: Boolean = false,
    val progress: BenchProgress? = null,
    val columns: List<BenchColumn> = emptyList(),
) {
    val isRunning: Boolean get() = progress != null
    val canRun: Boolean get() = !isRunning && files.any { it.checked }
    val needsMoreFiles: Boolean get() = scanned && files.size < 2
    val best: Map<BenchRow, Set<Int>> get() = bestOf(columns.map { (it as? BenchColumn.Done)?.bench })
    val tradeOff: SizeTradeOff? get() = tradeOff(columns.filterIsInstance<BenchColumn.Done>().map { it.bench })
}

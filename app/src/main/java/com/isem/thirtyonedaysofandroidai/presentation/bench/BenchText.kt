package com.isem.thirtyonedaysofandroidai.presentation.bench

/** One row of the table, as shown and as copied. [best] are the columns with the row's best value. */
data class TableLine(val label: String, val cells: List<String>, val best: Set<Int> = emptySet())

/**
 * The table as plain text for Copy results: one padded column per model, the best values marked
 * with *, then the trade-off line. Trailing spaces are trimmed so the text pastes cleanly.
 */
fun plainTable(title: String, names: List<String>, lines: List<TableLine>, footer: String?): String {
    val labelWidth = (lines.maxOfOrNull { it.label.length } ?: 0) + 2
    val widths = names.indices.map { i -> maxOf(names[i].length, lines.maxOfOrNull { it.cells[i].length + 1 } ?: 0) + 2 }
    return buildString {
        appendLine(title)
        append("".padEnd(labelWidth))
        names.forEachIndexed { i, name -> append(name.padEnd(widths[i])) }
        appendLine()
        lines.forEach { line ->
            append(line.label.padEnd(labelWidth))
            line.cells.forEachIndexed { i, cell -> append((cell + if (i in line.best) "*" else "").padEnd(widths[i])) }
            appendLine()
        }
        if (footer != null) appendLine(footer)
    }.lines().joinToString("\n") { it.trimEnd() }.trimEnd()
}

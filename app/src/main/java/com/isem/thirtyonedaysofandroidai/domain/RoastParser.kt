package com.isem.thirtyonedaysofandroidai.domain

/** A reply that follows the Roast / Fix / Score format. */
data class RoastResult(val roast: String, val fix: String, val score: Int)

// "Roast: …", "**Fix:**", "score : 7/10" at the start of a line. "Code:" is matched too, so an
// echoed code line ends the fix. Indented lines are not labels: `    code: String,` is Kotlin.
private val labelLine = Regex("""^[*_]*(code|roast|fix|score)[*_]*\s*:[*_]*\s?(.*)$""", RegexOption.IGNORE_CASE)
private val fenceLine = Regex("""^\s*```.*$""")
private val outOfTen = Regex("""(\d+)\s*/\s*10""")
private val leadingNumber = Regex("""^\D*?(\d+)""")

/**
 * Reads the lines that start with "Roast:", "Fix:" and "Score:". The fix can span several
 * lines and may sit in a ``` block. Returns null when a label is missing, empty or the score
 * is not 0–10, so the caller can show the plain reply instead.
 */
fun parseRoast(reply: String): RoastResult? {
    val sections = mutableMapOf<String, MutableList<String>>()
    var current: MutableList<String>? = null
    var inFence = false
    for (line in reply.lines()) {
        // Inside a ``` block every line is code, even one that looks like a label.
        val match = if (inFence) null else labelLine.find(line)
        // A fence can open on its own line or right after a label ("Fix: ```kotlin").
        if (line.split("```").size % 2 == 0) inFence = !inFence
        if (match != null) {
            val label = match.groupValues[1].lowercase()
            // The first section with a label wins; a repeated label is ignored.
            current = if (label in sections) null else mutableListOf<String>().also { sections[label] = it }
            current?.add(match.groupValues[2])
        } else {
            current?.add(line)
        }
    }

    val roast = sections["roast"]?.joinToString(" ") { it.trim() }?.trim()?.trimMarkdown()
    val fix = sections["fix"]
        ?.filterNot { fenceLine.matches(it) }
        ?.joinToString("\n")
        ?.trimIndent()
        ?.trim()
    val score = sections["score"]?.joinToString(" ")?.let(::readScore)

    if (roast.isNullOrEmpty() || fix.isNullOrEmpty() || score == null) return null
    return RoastResult(roast, fix, score)
}

/** The first "n/10" (or else the first number) in [text], if it is 0–10. */
internal fun readScore(text: String): Int? {
    val number = (outOfTen.find(text) ?: leadingNumber.find(text))?.groupValues?.get(1)?.toIntOrNull()
    return number?.takeIf { it in 0..10 }
}

private fun String.trimMarkdown(): String = trim('*', '_', ' ')

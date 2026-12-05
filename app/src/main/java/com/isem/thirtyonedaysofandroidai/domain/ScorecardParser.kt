package com.isem.thirtyonedaysofandroidai.domain

/** The interviewer's final verdict. */
data class Scorecard(
    val score: Int,
    val strongest: String,
    val weakest: String,
    val studyNext: String,
)

// "Score: 7/10", "**Strongest:** …", "study next : Flows" at the start of a line.
private val scorecardLabel =
    Regex("""^[*_]*(score|strongest|weakest|study next)[*_]*\s*:[*_]*\s?(.*)$""", RegexOption.IGNORE_CASE)

/**
 * Reads the lines that start with "Score:", "Strongest:", "Weakest:" and "Study next:". A value
 * may continue on the next lines until the next label. Returns null when a label is missing or
 * empty, or the score is not 0–10, so the caller can show the plain reply instead.
 */
fun parseScorecard(reply: String): Scorecard? {
    val sections = mutableMapOf<String, MutableList<String>>()
    var current: MutableList<String>? = null
    for (line in reply.lines()) {
        val match = scorecardLabel.find(line)
        if (match != null) {
            val label = match.groupValues[1].lowercase().replace(Regex("""\s+"""), " ")
            // The first section with a label wins; a repeated label is ignored.
            current = if (label in sections) null else mutableListOf<String>().also { sections[label] = it }
            current?.add(match.groupValues[2])
        } else {
            current?.add(line)
        }
    }
    fun text(label: String) = sections[label]
        ?.joinToString(" ") { it.trim() }
        ?.trim()
        ?.trim('*', '_', ' ')
        ?.takeIf { it.isNotEmpty() }

    val score = sections["score"]?.joinToString(" ")?.let(::readScore) ?: return null
    return Scorecard(
        score = score,
        strongest = text("strongest") ?: return null,
        weakest = text("weakest") ?: return null,
        studyNext = text("study next") ?: return null,
    )
}

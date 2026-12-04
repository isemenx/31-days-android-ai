package com.isem.thirtyonedaysofandroidai.domain

import kotlin.math.exp
import kotlin.random.Random

// Made-up model scores (logits) for the next word after
// "The best thing about Android is that it's…". A real model scores every token it knows.
val scores = mapOf(
    "flexible" to 3.0, "open" to 2.6, "fun" to 2.0,
    "everywhere" to 1.4, "chaotic" to 0.6, "purple" to -1.0,
)

/** Softmax: divides each score by [temperature], then scales the weights to add up to 1. Most likely first. */
fun probabilities(
    scores: Map<String, Double>,
    temperature: Double,
): List<Pair<String, Double>> {
    val weights = scores.mapValues { exp(it.value / temperature) }
    val total = weights.values.sum()
    return weights.map { (word, w) -> word to w / total }
        .sortedByDescending { it.second }
}

/** Keeps the best [topK] words, stops once their total reaches [topP], then rescales the rest to add up to 1. */
fun shortlist(
    words: List<Pair<String, Double>>,
    topK: Int,
    topP: Double,
): List<Pair<String, Double>> {
    var sum = 0.0
    val kept = words.take(topK).takeWhile { (_, p) ->
        (sum < topP).also { sum += p }
    }
    val total = kept.sumOf { it.second }
    return kept.map { (word, p) -> word to p / total }
}

/** Draws a number in [0, 1) and walks down the list; likely words cover more of the range. */
fun pick(words: List<Pair<String, Double>>, random: Random = Random): String {
    var r = random.nextDouble()
    for ((word, p) in words) {
        r -= p
        if (r < 0) return word
    }
    // Rounding can leave r a hair above 0 after the last word.
    return words.last().first
}

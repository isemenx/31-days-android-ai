package com.isem.thirtyonedaysofandroidai.domain

import kotlinx.coroutines.CompletableDeferred

/**
 * Answers with [reply] and remembers each prompt. [failures] are thrown first, one per call;
 * [gate] holds every call until it completes.
 */
class FakeNotesModel(
    var reply: RawAnswer? = RawAnswer(found = false, answer = "", citations = emptyList()),
    val failures: MutableList<Exception> = mutableListOf(),
    var gate: CompletableDeferred<Unit>? = null,
) : NotesModel {
    val prompts = mutableListOf<String>()

    override suspend fun answer(prompt: String): RawAnswer? {
        prompts += prompt
        gate?.await()
        if (failures.isNotEmpty()) throw failures.removeAt(0)
        return reply
    }
}

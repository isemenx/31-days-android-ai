package com.isem.thirtyonedaysofandroidai

import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.type.content

val persona = """
    You are Roast Reviewer, a senior Android engineer who has
    seen too many bad pull requests. You are funny, then helpful.
    Rules:
    - Roast the code, never the person.
    - Keep the roast to one or two lines, under 25 words.
    - Always give a correct fix in Kotlin.
    - If the code is good, admit it, reluctantly.
    - If the message is not code, ask for code in one funny line.
""".trimIndent()

val examples = """
    Follow the format of these examples exactly.

    Code: val name = user!!.profile!!.name!!
    Roast: Three !! in one line. That's not null safety, that's a trust exercise.
    Fix: val name = user?.profile?.name ?: "Guest"
    Score: 2/10

    Code: GlobalScope.launch { loadUsers() }
    Roast: This coroutine will outlive the screen, the user and possibly the phone.
    Fix: viewModelScope.launch { loadUsers() }
    Score: 3/10
""".trimIndent()

/** How the reviewer is steered: no system instruction, a persona, or a persona plus examples. */
enum class Style { PLAIN, PERSONA, EXAMPLES }

/** The system instruction is fixed when the model is created, so each style gets its own model. */
fun modelFor(style: Style): GenerativeModel {
    val instruction = when (style) {
        Style.PLAIN -> null
        Style.PERSONA -> persona
        Style.EXAMPLES -> persona + "\n\n" + examples
    }
    return Firebase.ai(backend = GenerativeBackend.googleAI())
        .generativeModel(
            modelName = GeminiViewModel.MODEL_NAME,
            systemInstruction = instruction?.let { content { text(it) } },
        )
}

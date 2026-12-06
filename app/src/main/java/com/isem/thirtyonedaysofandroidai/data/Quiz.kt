package com.isem.thirtyonedaysofandroidai.data

import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.isem.thirtyonedaysofandroidai.domain.HintClient
import com.isem.thirtyonedaysofandroidai.domain.Question
import com.isem.thirtyonedaysofandroidai.domain.QuizSource
import org.json.JSONObject

// Day 6 "Reliable output", from the course. The schema controls the shape of the reply;
// the instruction controls its content. Every field is required unless marked optional.
val quizSchema = Schema.obj(
    mapOf(
        "questions" to Schema.array(
            Schema.obj(
                mapOf(
                    "question" to Schema.string(),
                    "options" to Schema.array(Schema.string()),
                    "answer" to Schema.integer(),
                    "explanation" to Schema.string(),
                    "level" to Schema.enumeration(listOf("easy", "medium", "hard")),
                )
            )
        )
    )
)

// Asks for 12 questions when the game needs 10, because some fail the checks.
val quizMaster = """
    You write questions for a TV-style quiz game.
    - Write 12 questions on the player's topic, from easy to hard.
    - Each question has exactly 4 options, and only one is correct.
    - "answer" is the position of the correct option: 0, 1, 2 or 3.
    - Use well-known facts only. If you are not sure, pick another question.
    - "explanation" is one short sentence on why the answer is right.
    - If the topic is unsafe or makes no sense, use "General knowledge".
""".trimIndent()

/** JSON output: every reply is JSON in exactly the [quizSchema] shape. */
fun quizModel(): GenerativeModel =
    Firebase.ai(backend = GenerativeBackend.googleAI())
        .generativeModel(
            modelName = MODEL_NAME,
            systemInstruction = content { text(quizMaster) },
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = quizSchema
            },
        )

/** Reads the reply into Kotlin. Throws if the JSON is broken; [FirebaseQuizSource] catches it. */
fun parseQuiz(json: String): List<Question> {
    val list = JSONObject(json).getJSONArray("questions")
    return List(list.length()) { i ->
        val q = list.getJSONObject(i)
        val options = q.getJSONArray("options")
        Question(
            question = q.getString("question"),
            options = List(options.length()) { options.getString(it) },
            answer = q.getInt("answer"),
            explanation = q.getString("explanation"),
            level = q.getString("level"),
        )
    }
}

/** [QuizSource] backed by [quizModel]. Broken JSON gives an empty list, so the game asks again. */
class FirebaseQuizSource(private val model: GenerativeModel = quizModel()) : QuizSource {
    override suspend fun questions(topic: String): List<Question> {
        val json = model.generateContent("Topic: $topic").text.orEmpty()
        return runCatching { parseQuiz(json) }
            .onSuccess { questions ->
                // Each question as the model wrote it, before the shuffle, so its facts can be checked.
                questions.forEachIndexed { i, q ->
                    val letter = "ABCD".getOrElse(q.answer) { '?' }
                    val right = q.options.getOrElse(q.answer) { "?" }
                    Log.d(QUIZ_TAG, "Q${i + 1} [$letter] ${q.question} -> $right. ${q.explanation}")
                }
            }
            .onFailure { Log.w(QUIZ_TAG, "Broken JSON: ${it.message}") }
            .getOrDefault(emptyList())
    }
}

const val QUIZ_TAG = "Quiz"

// "Ask the AI": a second model with the same Firebase setup but no schema, so it replies in plain text.
// The "another way" rule came from the emulator: for "12 points" the first hint quoted "douze points".
private val quizHelper = """
    You help a player in a TV-style quiz game.
    - Reply with one short hint sentence, under 25 words.
    - Never name, quote or spell out the correct option, and never give its letter or position.
    - Don't give it away another way either: no translations, synonyms, nicknames or famous
      phrases that contain it.
    - Point the player towards the right way of thinking instead.
""".trimIndent()

fun hintModel(): GenerativeModel =
    Firebase.ai(backend = GenerativeBackend.googleAI())
        .generativeModel(
            modelName = MODEL_NAME,
            systemInstruction = content { text(quizHelper) },
        )

/** [HintClient] backed by [hintModel]. Shows the model only the options still on screen. */
class FirebaseHintClient(private val model: GenerativeModel = hintModel()) : HintClient {
    override suspend fun hint(question: Question, visibleOptions: List<Int>): String {
        val prompt = buildString {
            appendLine("Question: ${question.question}")
            appendLine("Options:")
            visibleOptions.forEach { appendLine("- ${question.options[it]}") }
            appendLine("Correct option (do not reveal it): ${question.options[question.answer]}")
            append("Give me a one-line hint.")
        }
        return model.generateContent(prompt).text.orEmpty().trim()
    }
}

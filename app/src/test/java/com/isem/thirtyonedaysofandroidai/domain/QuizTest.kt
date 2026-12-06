package com.isem.thirtyonedaysofandroidai.domain

import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.containsExactlyInAnyOrder
import assertk.assertions.doesNotContain
import assertk.assertions.hasSize
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isNotNull
import assertk.assertions.isNull
import assertk.assertions.isTrue
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import kotlin.random.Random

class QuizTest {

    @Test
    fun `a question with 4 different options and an answer in range is valid`() {
        assertThat(sampleQuestion().isValid()).isTrue()
    }

    @Test
    fun `a blank question is not valid`() {
        assertThat(sampleQuestion().copy(question = "  ").isValid()).isFalse()
    }

    @Test
    fun `3 or 5 options are not valid`() {
        val q = sampleQuestion()
        assertThat(q.copy(options = q.options.take(3)).isValid()).isFalse()
        assertThat(q.copy(options = q.options + "Extra").isValid()).isFalse()
    }

    @Test
    fun `options that repeat ignoring case and spaces are not valid`() {
        val q = sampleQuestion().copy(options = listOf("Paris", " paris ", "Rome", "Oslo"))
        assertThat(q.isValid()).isFalse()
    }

    @Test
    fun `an answer outside 0 to 3 is not valid`() {
        assertThat(sampleQuestion().copy(answer = 4).isValid()).isFalse()
        assertThat(sampleQuestion().copy(answer = -1).isValid()).isFalse()
    }

    @Test
    fun `shuffled keeps the same options and the answer still points at the right one`() {
        val q = sampleQuestion(answer = 2)
        repeat(20) { seed ->
            val s = q.shuffled(Random(seed))
            assertThat(s.options).containsExactlyInAnyOrder(*q.options.toTypedArray())
            assertThat(s.options[s.answer]).isEqualTo("Right 1")
        }
    }

    @Test
    fun `shuffled moves the answer to different positions`() {
        val q = sampleQuestion(answer = 0)
        val positions = (0 until 40).map { q.shuffled(Random(it)).answer }.toSet()
        assertThat(positions.size > 1).isTrue()
    }

    @Test
    fun `fiftyFifty hides exactly two options and never the answer`() {
        val q = sampleQuestion(answer = 3)
        repeat(20) { seed ->
            val hidden = q.fiftyFifty(Random(seed))
            assertThat(hidden).hasSize(2)
            assertThat(hidden).doesNotContain(3)
        }
    }

    @Test
    fun `newGame returns 10 shuffled questions when enough are valid`() = runTest {
        val source = FakeQuizSource().apply { replies.add(sampleQuestions(12)) }
        val game = newGame("Space", source, Random(1))
        assertThat(game).isNotNull().hasSize(10)
        game!!.forEachIndexed { i, q -> assertThat(q.options[q.answer]).isEqualTo("Right ${i + 1}") }
        assertThat(source.topics).containsExactly("Space")
    }

    @Test
    fun `newGame drops invalid questions and asks once more when fewer than 10 survive`() = runTest {
        val broken = sampleQuestions(12).mapIndexed { i, q -> if (i < 3) q.copy(answer = 7) else q }
        val source = FakeQuizSource().apply {
            replies.add(broken)
            replies.add(sampleQuestions(11))
        }
        val log = mutableListOf<String>()
        val game = newGame("Food", source, Random(1)) { log += it }
        assertThat(game).isNotNull().hasSize(10)
        assertThat(source.topics).containsExactly("Food", "Food")
        assertThat(log).containsExactly(
            "Valid: 9 of 12",
            "Answers before shuffle: A=2 B=2 C=2 D=3",
            "Valid: 11 of 11",
            "Answers before shuffle: A=3 B=3 C=3 D=2",
        )
    }

    @Test
    fun `newGame returns null when both tries fail the checks`() = runTest {
        val source = FakeQuizSource().apply {
            replies.add(emptyList<Question>()) // broken JSON
            replies.add(sampleQuestions(9))
        }
        val log = mutableListOf<String>()
        assertThat(newGame("Food", source, Random(1)) { log += it }).isNull()
        assertThat(log).containsExactly(
            "Valid: 0 of 0",
            "Answers before shuffle: A=0 B=0 C=0 D=0",
            "Valid: 9 of 9",
            "Answers before shuffle: A=3 B=2 C=2 D=2",
        )
    }

    @Test
    fun `answerPositions counts where the right answer sits and skips answers out of range`() {
        val questions = listOf(
            sampleQuestion(1, answer = 0),
            sampleQuestion(2, answer = 0),
            sampleQuestion(3, answer = 2),
            sampleQuestion(4, answer = 3),
            sampleQuestion(5).copy(answer = 7),
        )
        assertThat(questions.answerPositions()).isEqualTo("A=2 B=0 C=1 D=1")
    }

    @Test
    fun `prizeAfter gives the last prize reached or zero`() {
        assertThat(prizeAfter(0)).isEqualTo("€0")
        assertThat(prizeAfter(1)).isEqualTo("€100")
        assertThat(prizeAfter(7)).isEqualTo("€50,000")
        assertThat(prizeAfter(10)).isEqualTo("€1,000,000")
    }

    @Test
    fun `a hint that quotes the right option reveals it, ignoring case`() {
        val q = sampleQuestion(answer = 1).copy(options = listOf("10", "12", "8", "5"))
        assertThat(q.revealedBy("It's 12, the famous douze points.")).isTrue()
        assertThat(sampleQuestion().revealedBy("Surely it is RIGHT 1!")).isTrue()
    }

    @Test
    fun `only whole words count as revealing`() {
        val q = sampleQuestion(answer = 1).copy(options = listOf("10", "12", "8", "5"))
        assertThat(q.revealedBy("Think of 1200 years ago.")).isFalse()
        assertThat(q.revealedBy("Think of the famous douze points.")).isFalse()
    }

    @Test
    fun `the ladder has a prize for every question`() {
        assertThat(prizes).hasSize(QUESTIONS_PER_GAME)
    }
}

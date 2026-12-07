package com.isem.thirtyonedaysofandroidai.presentation.millionaire

import com.isem.thirtyonedaysofandroidai.domain.FakeConnectivity
import com.isem.thirtyonedaysofandroidai.domain.AiException
import com.isem.thirtyonedaysofandroidai.domain.AiError
import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.hasSize
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isInstanceOf
import assertk.assertions.isNotNull
import assertk.assertions.isNull
import assertk.assertions.isTrue
import com.isem.thirtyonedaysofandroidai.domain.FakeHintClient
import com.isem.thirtyonedaysofandroidai.domain.FakeQuizSource
import com.isem.thirtyonedaysofandroidai.domain.Question
import com.isem.thirtyonedaysofandroidai.domain.sampleQuestions
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import java.io.IOException
import kotlin.random.Random

@OptIn(ExperimentalCoroutinesApi::class)
class QuizViewModelTest {

    private val source = FakeQuizSource()
    private val hints = FakeHintClient()
    private val network = FakeConnectivity()
    private val main = UnconfinedTestDispatcher()
    private lateinit var viewModel: QuizViewModel

    private val state get() = viewModel.uiState.value
    private val question get() = state.current!!
    private fun wrongOption(q: Question = question) = (q.answer + 1) % 4

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(main)
        viewModel = QuizViewModel(source, hints, network, Random(42))
    }

    @AfterEach
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun startGame(topic: String = "Space") {
        source.replies.add(sampleQuestions(12))
        viewModel.selectTopic(topic)
        viewModel.start()
    }

    private fun answerRight() {
        viewModel.answer(question.answer)
        viewModel.next()
    }

    @Test
    fun `start shows the loading state, then the first question`() {
        source.gate = CompletableDeferred()
        source.replies.add(sampleQuestions(12))
        viewModel.selectTopic("Space")
        viewModel.start()

        assertThat(state.isLoading).isTrue()
        assertThat(state.step).isEqualTo(MillionaireStep.Topic)

        source.gate!!.complete(Unit)
        assertThat(state.isLoading).isFalse()
        assertThat(state.step).isEqualTo(MillionaireStep.Playing)
        assertThat(state.questions).hasSize(10)
        assertThat(state.index).isEqualTo(0)
        assertThat(state.prizeAtStake).isEqualTo("€100")
        assertThat(source.topics).containsExactly("Space")
    }

    @Test
    fun `a typed topic wins over the chip`() {
        viewModel.selectTopic("Food")
        viewModel.setCustomTopic("Formula 1")
        source.replies.add(sampleQuestions(12))
        viewModel.start()
        assertThat(source.topics).containsExactly("Formula 1")
        assertThat(state.selectedTopic).isNull()
    }

    @Test
    fun `start does nothing without a topic`() {
        viewModel.start()
        assertThat(source.topics).isEmpty()
        assertThat(state.isLoading).isFalse()
    }

    @Test
    fun `when newGame returns null the screen shows the failed checks error and Retry asks again`() {
        source.replies.add(sampleQuestions(5))
        source.replies.add(sampleQuestions(5))
        viewModel.selectTopic("Space")
        viewModel.start()

        assertThat(state.error).isEqualTo(QuizError.FailedChecks)
        assertThat(state.step).isEqualTo(MillionaireStep.Topic)
        assertThat(state.isLoading).isFalse()

        source.replies.add(sampleQuestions(12))
        viewModel.retry()
        assertThat(state.error).isNull()
        assertThat(state.step).isEqualTo(MillionaireStep.Playing)
        assertThat(source.topics).containsExactly("Space", "Space", "Space")
    }

    @Test
    fun `a failed request shows its message and can be retried`() {
        source.replies += IOException("offline")
        viewModel.selectTopic("Space")
        viewModel.start()
        assertThat(state.error).isEqualTo(QuizError.Ai(AiError.UNKNOWN))

        source.replies.add(sampleQuestions(12))
        viewModel.retry()
        assertThat(state.step).isEqualTo(MillionaireStep.Playing)
    }

    @Test
    fun `a right answer is coloured first, then Next moves up the ladder`() {
        startGame()
        viewModel.answer(question.answer)
        assertThat(state.isRight).isTrue()
        assertThat(state.correctCount).isEqualTo(1)
        assertThat(state.index).isEqualTo(0)

        viewModel.next()
        assertThat(state.index).isEqualTo(1)
        assertThat(state.picked).isNull()
        assertThat(state.prizeAtStake).isEqualTo("€200")
    }

    @Test
    fun `a second tap on the same question is ignored`() {
        startGame()
        val wrong = wrongOption()
        viewModel.answer(question.answer)
        viewModel.answer(wrong)
        assertThat(state.picked).isEqualTo(question.answer)
    }

    @Test
    fun `after question 10 the player wins a million`() {
        startGame()
        repeat(10) { answerRight() }
        assertThat(state.step).isEqualTo(MillionaireStep.Result(10, null))
        assertThat((state.step as MillionaireStep.Result).prize).isEqualTo("€1,000,000")
    }

    @Test
    fun `a wrong answer ends the game with the last prize reached and the missed question`() {
        startGame()
        repeat(3) { answerRight() }
        val missed = question
        viewModel.answer(wrongOption())
        assertThat(state.isRight).isFalse()
        viewModel.next()
        assertThat(state.step).isEqualTo(MillionaireStep.Result(3, missed))
        assertThat((state.step as MillionaireStep.Result).prize).isEqualTo("€500")
    }

    @Test
    fun `a wrong first answer wins nothing`() {
        startGame()
        viewModel.answer(wrongOption())
        viewModel.next()
        assertThat((state.step as MillionaireStep.Result).prize).isEqualTo("€0")
    }

    @Test
    fun `next does nothing before an answer`() {
        startGame()
        viewModel.next()
        assertThat(state.index).isEqualTo(0)
    }

    @Test
    fun `50-50 hides two wrong options once per game`() {
        startGame()
        viewModel.fiftyFifty()
        val hidden = state.hidden
        assertThat(hidden).hasSize(2)
        assertThat(question.answer in hidden).isFalse()
        assertThat(state.fiftyFiftyUsed).isTrue()

        answerRight()
        assertThat(state.hidden).isEmpty()
        viewModel.fiftyFifty()
        assertThat(state.hidden).isEmpty()
    }

    @Test
    fun `a hidden option can't be picked`() {
        startGame()
        viewModel.fiftyFifty()
        viewModel.answer(state.hidden.first())
        assertThat(state.picked).isNull()
    }

    @Test
    fun `Ask the AI shows a hint once per game and sends only the visible options`() {
        startGame()
        viewModel.fiftyFifty()
        hints.replies += "Think of the red planet."
        viewModel.askAi()

        assertThat(state.hint).isEqualTo("Think of the red planet.")
        assertThat(state.askAiUsed).isTrue()
        val (asked, visible) = hints.asked.single()
        assertThat(asked).isEqualTo(question)
        assertThat(visible).isEqualTo((0..3).filterNot { it in state.hidden })

        answerRight()
        assertThat(state.hint).isNull()
        viewModel.askAi()
        assertThat(hints.asked).hasSize(1)
    }

    @Test
    fun `a failed hint shows an error and can be asked again`() {
        startGame()
        hints.replies += IOException("timeout")
        viewModel.askAi()
        assertThat(state.hintError).isEqualTo(QuizError.Ai(AiError.UNKNOWN))
        assertThat(state.askAiUsed).isFalse()

        viewModel.askAi()
        assertThat(state.hint).isEqualTo("Think about it.")
        assertThat(state.hintError).isNull()
    }

    @Test
    fun `a blank hint counts as a failure`() {
        startGame()
        hints.replies += "  "
        viewModel.askAi()
        assertThat(state.hint).isNull()
        assertThat(state.hintError).isNotNull().isInstanceOf(QuizError.Failure::class)
        assertThat(state.askAiUsed).isFalse()
    }

    @Test
    fun `a hint that names the answer is hidden and the lifeline stays available`() {
        startGame()
        hints.replies += "It must be ${question.options[question.answer]}."
        viewModel.askAi()
        assertThat(state.hint).isNull()
        assertThat(state.hintError).isEqualTo(QuizError.Failure("The hint gave the answer away."))
        assertThat(state.askAiUsed).isFalse()
    }

    @Test
    fun `Retry uses a topic picked after the error`() {
        source.replies.add(sampleQuestions(5))
        source.replies.add(sampleQuestions(5))
        viewModel.selectTopic("Space")
        viewModel.start()
        viewModel.selectTopic("Food")
        source.replies.add(sampleQuestions(12))
        viewModel.retry()
        assertThat(source.topics).containsExactly("Space", "Space", "Food")
        assertThat(state.topic).isEqualTo("Food")
    }

    @Test
    fun `lifelines can't be used after answering`() {
        startGame()
        viewModel.answer(question.answer)
        viewModel.fiftyFifty()
        viewModel.askAi()
        assertThat(state.fiftyFiftyUsed).isFalse()
        assertThat(hints.asked).isEmpty()
    }

    @Test
    fun `report keeps the question and the topic and shows the thank-you once`() {
        startGame(topic = "Eurovision")
        viewModel.report()
        viewModel.report()
        assertThat(state.reports).containsExactly(Report(question, "Eurovision"))
        assertThat(state.isCurrentReported).isTrue()

        answerRight()
        assertThat(state.isCurrentReported).isFalse()
    }

    @Test
    fun `play again goes back to the topic screen and keeps the topic and reports`() {
        startGame(topic = "Food")
        viewModel.report()
        viewModel.fiftyFifty()
        viewModel.answer(wrongOption())
        viewModel.next()

        viewModel.playAgain()
        assertThat(state.step).isEqualTo(MillionaireStep.Topic)
        assertThat(state.selectedTopic).isEqualTo("Food")
        assertThat(state.reports).hasSize(1)
        assertThat(state.fiftyFiftyUsed).isFalse()
        assertThat(state.questions).isEmpty()
    }

    @Test
    fun `a new game resets the lifelines`() {
        startGame()
        viewModel.fiftyFifty()
        viewModel.askAi()
        viewModel.answer(wrongOption())
        viewModel.next()
        viewModel.playAgain()

        startGame()
        assertThat(state.fiftyFiftyUsed).isFalse()
        assertThat(state.askAiUsed).isFalse()
        assertThat(state.hint).isNull()
    }

    @Test
    fun `offline fails at once without asking for questions`() {
        network.online = false
        viewModel.selectTopic("Space")
        viewModel.start()

        assertThat(state.error).isEqualTo(QuizError.Ai(AiError.OFFLINE))
        assertThat(state.isLoading).isFalse()
        assertThat(source.topics).isEmpty()
    }

    @Test
    fun `a busy server is tried again by itself before the game starts`() {
        source.replies += AiException(AiError.SERVER_BUSY)
        source.replies.add(sampleQuestions(12))
        viewModel.selectTopic("Space")
        viewModel.start()
        assertThat(state.retrying).isEqualTo(AiError.SERVER_BUSY)

        main.scheduler.advanceUntilIdle()

        assertThat(state.step).isEqualTo(MillionaireStep.Playing)
        assertThat(state.retrying).isNull()
        assertThat(source.topics).containsExactly("Space", "Space")
    }

    @Test
    fun `a blocked hint is not tried again and can be asked again`() {
        startGame()
        hints.replies += AiException(AiError.BLOCKED)
        viewModel.askAi()

        assertThat(state.hintError).isEqualTo(QuizError.Ai(AiError.BLOCKED))
        assertThat(hints.asked).hasSize(1)
        assertThat(state.askAiUsed).isFalse()
    }
}

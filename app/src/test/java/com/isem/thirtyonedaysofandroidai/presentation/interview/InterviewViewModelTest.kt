package com.isem.thirtyonedaysofandroidai.presentation.interview

import kotlin.random.Random
import com.isem.thirtyonedaysofandroidai.domain.InterviewChatFactory
import com.isem.thirtyonedaysofandroidai.domain.FakeConnectivity
import com.isem.thirtyonedaysofandroidai.domain.AiException
import com.isem.thirtyonedaysofandroidai.domain.AiError
import assertk.assertThat
import assertk.assertions.hasSize
import assertk.assertions.containsExactly
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isNotNull
import assertk.assertions.isNull
import assertk.assertions.isTrue
import assertk.assertions.prop
import com.isem.thirtyonedaysofandroidai.domain.FakeInterviewChat
import com.isem.thirtyonedaysofandroidai.domain.Memory
import com.isem.thirtyonedaysofandroidai.domain.Reply
import com.isem.thirtyonedaysofandroidai.domain.Scorecard
import com.isem.thirtyonedaysofandroidai.domain.Usage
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

@OptIn(ExperimentalCoroutinesApi::class)
class InterviewViewModelTest {

    private val chat = FakeInterviewChat()
    private val network = FakeConnectivity()
    private val main = UnconfinedTestDispatcher()
    private val created = mutableListOf<Pair<String, String>>()
    private lateinit var viewModel: InterviewViewModel

    private val state get() = viewModel.uiState.value

    private val fullCard = "Score: 7/10\nStrongest: Answer 2, clear.\nWeakest: Answer 4, vague.\nStudy next: Flows"
    private val shortCard = "Score: 5/10\nStrongest: Answer 5\nWeakest: Answers 1 and 2 are missing.\nStudy next: Testing"

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(main)
        val factory = InterviewChatFactory { topic, level ->
            created += topic to level
            chat
        }
        viewModel = InterviewViewModel(factory, network, Random(1))
    }

    @AfterEach
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun answer(text: String) {
        viewModel.setDraft(text)
        viewModel.submit()
    }

    /** Starts and answers questions 1–4, so the next answer is the last one. */
    private fun reachLastQuestion() {
        viewModel.start()
        repeat(4) { answer("answer ${it + 1}") }
    }

    @Test
    fun `starts on Setup with Compose and Mid`() {
        assertThat(state.step).isEqualTo(InterviewStep.Setup)
        assertThat(state.topic).isEqualTo(Topic.COMPOSE)
        assertThat(state.level).isEqualTo(Level.MID)
        assertThat(created).isEmpty()
    }

    @Test
    fun `start creates one chat for the topic and level and asks for question 1`() {
        chat.replies += Reply("What does remember do?", Usage(120, 15))
        viewModel.setTopic(Topic.COROUTINES)
        viewModel.setLevel(Level.SENIOR)

        viewModel.start()

        assertThat(created).containsExactly("Coroutines" to "Senior")
        assertThat(chat.asked).containsExactly("I'm ready. Ask question 1." to Memory.FULL)
        assertThat(state.step).isEqualTo(InterviewStep.Chat)
        assertThat(state.messages).containsExactly(ChatMessage(fromInterviewer = true, text = "What does remember do?"))
        assertThat(state.questionNumber).isEqualTo(1)
    }

    @Test
    fun `the app numbers each answer and sends it with full memory`() {
        viewModel.start()
        answer("I'd use remember.")
        answer("  rememberSaveable  ")

        assertThat(chat.asked.drop(1)).containsExactly(
            "Answer 1 of 5: I'd use remember." to Memory.FULL,
            "Answer 2 of 5: rememberSaveable" to Memory.FULL,
        )
        assertThat(state.answered).isEqualTo(2)
        assertThat(state.questionNumber).isEqualTo(3)
        assertThat(state.draft).isEqualTo("")
    }

    @Test
    fun `remembers each successful turn`() {
        val first = Reply("Q1", Usage(100, 10))
        val second = Reply("Q2", Usage(150, 12))
        chat.replies.addAll(listOf(first, second))

        viewModel.start()
        answer("A1")

        assertThat(chat.remembered).containsExactly(
            "I'm ready. Ask question 1." to first,
            "Answer 1 of 5: A1" to second,
        )
    }

    @Test
    fun `a failed request is not remembered and keeps the typed answer`() {
        viewModel.start()
        chat.replies += IOException("offline")

        answer("my answer")

        assertThat(chat.remembered.map { it.first }).containsExactly("I'm ready. Ask question 1.")
        assertThat(state.error).isEqualTo(InterviewError.Ai(AiError.UNKNOWN))
        assertThat(state.draft).isEqualTo("my answer")
        assertThat(state.answered).isEqualTo(0)
        assertThat(state.messages.last().fromInterviewer).isTrue()
        assertThat(state.canSend).isFalse()
    }

    @Test
    fun `an empty reply fails like an error, is not remembered and still counts on the meter`() {
        viewModel.start()
        chat.replies += Reply("  **Answer 2 of 5:**  ", Usage(300, 5))

        answer("my answer")

        assertThat(chat.remembered.map { it.first }).containsExactly("I'm ready. Ask question 1.")
        assertThat(state.error).isEqualTo(InterviewError.EmptyReply)
        assertThat(state.draft).isEqualTo("my answer")
        assertThat(state.answered).isEqualTo(0)
        assertThat(state.messages.last().text).isEqualTo("Next question?")
        assertThat(state.requests.last()).isEqualTo(Usage(300, 5))

        viewModel.retry()

        assertThat(state.error).isNull()
        assertThat(state.answered).isEqualTo(1)
        assertThat(chat.remembered.last().first).isEqualTo("Answer 1 of 5: my answer")
    }

    @Test
    fun `an empty first question fails and retry asks for it again`() {
        chat.replies += Reply("", Usage(150, 0))

        viewModel.start()

        assertThat(state.error).isEqualTo(InterviewError.EmptyReply)
        assertThat(state.messages).isEmpty()
        assertThat(chat.remembered).isEmpty()
        assertThat(state.requests).containsExactly(Usage(150, 0))

        viewModel.retry()

        assertThat(chat.asked.map { it.first })
            .containsExactly("I'm ready. Ask question 1.", "I'm ready. Ask question 1.")
        assertThat(state.error).isNull()
        assertThat(state.messages.single().text).isEqualTo("Next question?")
    }

    @Test
    fun `an empty full-memory final reply stops before the last-3 request`() {
        viewModel.start()
        repeat(4) { answer("A${it + 1}") }
        chat.replies += Reply(" ", Usage(900, 0))

        answer("A5")

        assertThat(chat.asked.last()).isEqualTo("Answer 5 of 5: A5" to Memory.FULL)
        assertThat(state.step).isEqualTo(InterviewStep.Chat)
        assertThat(state.error).isEqualTo(InterviewError.EmptyReply)
        assertThat(state.draft).isEqualTo("A5")
        assertThat(state.requests.last()).isEqualTo(Usage(900, 0))
    }

    @Test
    fun `an empty final reply shows an error instead of the scorecard`() {
        viewModel.start()
        repeat(4) { answer("A${it + 1}") }
        chat.replies.addAll(listOf(Reply("Score: 7/10", Usage(900, 60)), Reply("", Usage(700, 0))))

        answer("A5")

        assertThat(state.step).isEqualTo(InterviewStep.Chat)
        assertThat(state.error).isEqualTo(InterviewError.EmptyReply)
        assertThat(state.draft).isEqualTo("A5")
        assertThat(state.requests.takeLast(2)).containsExactly(Usage(900, 60), Usage(700, 0))
    }

    @Test
    fun `retry sends the same answer again`() {
        viewModel.start()
        chat.replies += IOException("offline")
        answer("my answer")

        viewModel.retry()

        assertThat(chat.asked.map { it.first }).containsExactly(
            "I'm ready. Ask question 1.",
            "Answer 1 of 5: my answer",
            "Answer 1 of 5: my answer",
        )
        assertThat(state.error).isNull()
        assertThat(state.answered).isEqualTo(1)
        assertThat(state.messages.map { it.fromInterviewer }).containsExactly(true, false, true)
    }

    @Test
    fun `retry asks for question 1 again when the first request failed`() {
        chat.replies += IOException("offline")
        viewModel.start()

        viewModel.retry()

        assertThat(chat.asked.map { it.first }).containsExactly("I'm ready. Ask question 1.", "I'm ready. Ask question 1.")
        assertThat(state.messages).containsExactly(ChatMessage(true, "Next question?"))
    }

    @Test
    fun `Send is off while waiting and a second submit is ignored`() {
        viewModel.start()
        chat.gate = CompletableDeferred()
        answer("first")

        assertThat(state.isWaiting).isTrue()
        assertThat(state.canSend).isFalse()
        answer("second")
        assertThat(chat.asked.map { it.first }).containsExactly("I'm ready. Ask question 1.", "Answer 1 of 5: first")

        chat.gate!!.complete(Unit)
        assertThat(state.isWaiting).isFalse()
    }

    @Test
    fun `answer 5 is asked with full memory and with the last 3 turns, and neither is remembered`() {
        reachLastQuestion()
        chat.replies.addAll(listOf(Reply(fullCard, Usage(900, 60)), Reply(shortCard, Usage(400, 55))))

        answer("final answer")

        assertThat(chat.asked.takeLast(2)).containsExactly(
            "Answer 5 of 5: final answer" to Memory.FULL,
            "Answer 5 of 5: final answer" to Memory.LAST_3,
        )
        assertThat(chat.remembered.map { it.first }.last()).isEqualTo("Answer 4 of 5: answer 4")
        assertThat(state.step).isEqualTo(InterviewStep.Scorecard)
        assertThat(state.full).isNotNull().prop(FinalReport::scorecard)
            .isEqualTo(Scorecard(7, "Answer 2, clear.", "Answer 4, vague.", "Flows"))
        assertThat(state.short).isNotNull().prop(FinalReport::scorecard).isNotNull().prop(Scorecard::score).isEqualTo(5)
        assertThat(state.full!!.usage.input).isEqualTo(900)
        assertThat(state.short!!.usage.input).isEqualTo(400)
    }

    @Test
    fun `a reply without the scorecard lines is kept as plain text`() {
        reachLastQuestion()
        chat.replies.addAll(listOf(Reply("Thanks, well done!", Usage(900, 20)), Reply(shortCard, Usage(400, 55))))

        answer("final answer")

        assertThat(state.full).isNotNull().prop(FinalReport::scorecard).isNull()
        assertThat(state.full!!.reply).isEqualTo("Thanks, well done!")
    }

    @Test
    fun `the meter gets one bar per request and the totals add up`() {
        chat.replies.addAll(listOf(Reply("Q1", Usage(100, 10)), Reply("Q2", Usage(200, 20))))

        viewModel.start()
        answer("A1")

        assertThat(state.requests).containsExactly(Usage(100, 10), Usage(200, 20))
        assertThat(state.totalTokens).isEqualTo(330)
        assertThat(state.totalUsd).isEqualTo(Usage(100, 10).usd + Usage(200, 20).usd)
    }

    @Test
    fun `the last answer adds two bars, one per scorecard`() {
        reachLastQuestion()
        chat.replies.addAll(listOf(Reply(fullCard, Usage(900, 60)), Reply(shortCard, Usage(400, 55))))

        answer("final answer")

        assertThat(state.requests.size).isEqualTo(7)
        assertThat(state.requests.takeLast(2)).containsExactly(Usage(900, 60), Usage(400, 55))
    }

    @Test
    fun `a blank answer is not sent`() {
        viewModel.start()

        answer("   ")

        assertThat(chat.asked.size).isEqualTo(1)
    }

    @Test
    fun `new interview goes back to Setup and keeps the choices`() {
        viewModel.setTopic(Topic.TESTING)
        viewModel.start()
        answer("A1")

        viewModel.newInterview()

        assertThat(state).isEqualTo(InterviewUiState(topic = Topic.TESTING))
    }

    @Test
    fun `a question that copies the answer label is shown without it`() {
        chat.replies += Reply("Answer 2 of 5: How does Compose decide stability?", Usage(100, 10))

        viewModel.start()

        assertThat(state.messages.single().text).isEqualTo("How does Compose decide stability?")
        assertThat("**Answer 3 of 5:** Next?".withoutAnswerLabel()).isEqualTo("Next?")
        assertThat("Your Answer 2 of 5: was vague.".withoutAnswerLabel()).isEqualTo("Your Answer 2 of 5: was vague.")
    }

    @Test
    fun `a label before the question, after a line of feedback, is removed`() {
        val reply = "That misses SupervisorJob.\n\nAnswer 5 of 5: How does stateIn make a Flow hot?"

        assertThat(reply.withoutAnswerLabel())
            .isEqualTo("That misses SupervisorJob.\n\nHow does stateIn make a Flow hot?")
        assertThat("Good.\n  **Answer 4 of 5:** Why?".withoutAnswerLabel()).isEqualTo("Good.\nWhy?")
    }

    @Test
    fun `when the last-3 request fails, retry asks both final requests again`() {
        reachLastQuestion()
        chat.replies.addAll(listOf(Reply(fullCard, Usage(900, 60)), IOException("offline")))
        answer("final answer")

        assertThat(state.step).isEqualTo(InterviewStep.Chat)
        assertThat(state.draft).isEqualTo("final answer")

        chat.replies.addAll(listOf(Reply(fullCard, Usage(900, 60)), Reply(shortCard, Usage(400, 55))))
        viewModel.retry()

        assertThat(chat.asked.takeLast(4).map { it.second })
            .containsExactly(Memory.FULL, Memory.LAST_3, Memory.FULL, Memory.LAST_3)
        assertThat(state.step).isEqualTo(InterviewStep.Scorecard)
        // Every request that was really sent stays on the meter, the failed pair's FULL one too.
        assertThat(state.requests.size).isEqualTo(8)
    }

    @Test
    fun `offline fails at once and puts the answer back`() {
        viewModel.start()
        network.online = false
        val asked = chat.asked.size

        answer("my answer")

        assertThat(chat.asked.size).isEqualTo(asked)
        assertThat(state.error).isEqualTo(InterviewError.Ai(AiError.OFFLINE))
        assertThat(state.draft).isEqualTo("my answer")
        assertThat(state.isWaiting).isFalse()
    }

    @Test
    fun `a temporary error is tried again by itself`() {
        chat.replies += AiException(AiError.QUOTA)
        viewModel.start()
        assertThat(state.retrying).isEqualTo(AiError.QUOTA)
        assertThat(state.isWaiting).isTrue()

        main.scheduler.advanceUntilIdle()

        assertThat(state.retrying).isNull()
        assertThat(state.error).isNull()
        assertThat(state.messages).hasSize(1)
    }
}

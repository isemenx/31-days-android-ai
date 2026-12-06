package com.isem.thirtyonedaysofandroidai.di

import android.util.Log
import com.isem.thirtyonedaysofandroidai.data.FirebaseGeminiClient
import com.isem.thirtyonedaysofandroidai.data.FirebaseHintClient
import com.isem.thirtyonedaysofandroidai.data.FirebaseInterviewChat
import com.isem.thirtyonedaysofandroidai.data.Interview
import com.isem.thirtyonedaysofandroidai.data.FirebaseQuizSource
import com.isem.thirtyonedaysofandroidai.data.MODEL_NAME
import com.isem.thirtyonedaysofandroidai.data.QUIZ_TAG
import com.isem.thirtyonedaysofandroidai.data.modelFor
import com.isem.thirtyonedaysofandroidai.domain.GeminiClient
import com.isem.thirtyonedaysofandroidai.domain.GeminiClientFactory
import com.isem.thirtyonedaysofandroidai.domain.HintClient
import com.isem.thirtyonedaysofandroidai.domain.InterviewChatFactory
import com.isem.thirtyonedaysofandroidai.domain.QuizSource
import com.isem.thirtyonedaysofandroidai.presentation.gemini.GeminiViewModel
import com.isem.thirtyonedaysofandroidai.presentation.interview.InterviewViewModel
import com.isem.thirtyonedaysofandroidai.presentation.millionaire.QuizViewModel
import com.isem.thirtyonedaysofandroidai.presentation.roast.RoastViewModel
import com.isem.thirtyonedaysofandroidai.presentation.sampling.SamplingViewModel
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module
import kotlin.random.Random

/** Firebase-backed implementations of the domain interfaces. */
val dataModule = module {
    // The Gemini chat (Days 1–2) uses the model without a system instruction.
    single<GeminiClient> { FirebaseGeminiClient(MODEL_NAME) }
    // Roast My Code (Day 4): one model per style, each with its own system instruction.
    single { GeminiClientFactory { style -> FirebaseGeminiClient(modelFor(style)) } }
    // Mock Interviewer (Day 5): one model per interview, its system instruction names the topic and level.
    single { InterviewChatFactory { topic, level -> FirebaseInterviewChat(Interview(modelFor(topic, level))) } }
    // AI Millionaire (Day 6): JSON output with a schema for the questions, plain text for the hint.
    single<QuizSource> { FirebaseQuizSource() }
    single<HintClient> { FirebaseHintClient() }
}

val presentationModule = module {
    viewModel { GeminiViewModel(client = get()) }
    viewModel { SamplingViewModel() }
    viewModel { RoastViewModel(clientFactory = get()) }
    viewModel { InterviewViewModel(chatFactory = get()) }
    viewModel { QuizViewModel(source = get(), hints = get(), random = Random.Default, log = { Log.d(QUIZ_TAG, it) }) }
}

val appModules = listOf(dataModule, presentationModule)

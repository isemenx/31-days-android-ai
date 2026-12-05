package com.isem.thirtyonedaysofandroidai.di

import com.isem.thirtyonedaysofandroidai.data.FirebaseGeminiClient
import com.isem.thirtyonedaysofandroidai.data.FirebaseInterviewChat
import com.isem.thirtyonedaysofandroidai.data.Interview
import com.isem.thirtyonedaysofandroidai.data.MODEL_NAME
import com.isem.thirtyonedaysofandroidai.data.modelFor
import com.isem.thirtyonedaysofandroidai.domain.GeminiClient
import com.isem.thirtyonedaysofandroidai.domain.GeminiClientFactory
import com.isem.thirtyonedaysofandroidai.domain.InterviewChatFactory
import com.isem.thirtyonedaysofandroidai.presentation.gemini.GeminiViewModel
import com.isem.thirtyonedaysofandroidai.presentation.interview.InterviewViewModel
import com.isem.thirtyonedaysofandroidai.presentation.roast.RoastViewModel
import com.isem.thirtyonedaysofandroidai.presentation.sampling.SamplingViewModel
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

/** Firebase-backed implementations of the domain interfaces. */
val dataModule = module {
    // The Gemini chat (Days 1–2) uses the model without a system instruction.
    single<GeminiClient> { FirebaseGeminiClient(MODEL_NAME) }
    // Roast My Code (Day 4): one model per style, each with its own system instruction.
    single { GeminiClientFactory { style -> FirebaseGeminiClient(modelFor(style)) } }
    // Mock Interviewer (Day 5): one model per interview, its system instruction names the topic and level.
    single { InterviewChatFactory { topic, level -> FirebaseInterviewChat(Interview(modelFor(topic, level))) } }
}

val presentationModule = module {
    viewModel { GeminiViewModel(client = get()) }
    viewModel { SamplingViewModel() }
    viewModel { RoastViewModel(clientFactory = get()) }
    viewModel { InterviewViewModel(chatFactory = get()) }
}

val appModules = listOf(dataModule, presentationModule)

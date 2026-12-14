package com.isem.thirtyonedaysofandroidai.di

import android.os.SystemClock
import android.util.Log
import com.isem.thirtyonedaysofandroidai.data.AndroidConnectivity
import com.isem.thirtyonedaysofandroidai.data.BENCH_TAG
import com.isem.thirtyonedaysofandroidai.data.CloudEngine
import com.isem.thirtyonedaysofandroidai.data.HARNESS_TAG
import com.isem.thirtyonedaysofandroidai.data.DataStoreCloudPolicyStore
import com.isem.thirtyonedaysofandroidai.data.MODEL
import com.isem.thirtyonedaysofandroidai.data.ROUTER_TAG
import com.isem.thirtyonedaysofandroidai.data.readConditions
import com.isem.thirtyonedaysofandroidai.domain.CloudPolicyStore
import com.isem.thirtyonedaysofandroidai.domain.DownloadState
import com.isem.thirtyonedaysofandroidai.domain.ModelFile
import com.isem.thirtyonedaysofandroidai.domain.RoutingRules
import com.isem.thirtyonedaysofandroidai.presentation.routing.RoutingViewModel
import kotlinx.coroutines.flow.map
import com.isem.thirtyonedaysofandroidai.data.modelName
import com.isem.thirtyonedaysofandroidai.data.thermalStatus
import com.isem.thirtyonedaysofandroidai.domain.DeviceEngine
import com.isem.thirtyonedaysofandroidai.presentation.harness.HarnessViewModel
import com.isem.thirtyonedaysofandroidai.data.findModelFiles
import com.isem.thirtyonedaysofandroidai.data.modelsFolder
import com.isem.thirtyonedaysofandroidai.data.pssMb
import com.isem.thirtyonedaysofandroidai.data.AndroidDeviceInfo
import com.isem.thirtyonedaysofandroidai.data.MlKitNanoChecker
import com.isem.thirtyonedaysofandroidai.data.FirebaseCloudSummarizer
import com.isem.thirtyonedaysofandroidai.data.NanoSummarizer
import com.isem.thirtyonedaysofandroidai.data.SUMMARY_TAG
import com.isem.thirtyonedaysofandroidai.data.FirebaseGeminiClient
import com.isem.thirtyonedaysofandroidai.data.FirebaseHintClient
import com.isem.thirtyonedaysofandroidai.data.FirebaseInterviewChat
import com.isem.thirtyonedaysofandroidai.data.Interview
import com.isem.thirtyonedaysofandroidai.data.FirebaseQuizSource
import com.isem.thirtyonedaysofandroidai.data.LOCAL_TAG
import com.isem.thirtyonedaysofandroidai.data.LocalLlm
import com.isem.thirtyonedaysofandroidai.data.modelFile
import com.isem.thirtyonedaysofandroidai.data.WorkManagerDownloader
import com.isem.thirtyonedaysofandroidai.domain.ModelDownloader
import com.isem.thirtyonedaysofandroidai.presentation.setup.ModelSetupViewModel
import com.isem.thirtyonedaysofandroidai.data.QUIZ_TAG
import com.isem.thirtyonedaysofandroidai.data.modelFor
import com.isem.thirtyonedaysofandroidai.domain.CloudSummarizer
import com.isem.thirtyonedaysofandroidai.domain.Connectivity
import com.isem.thirtyonedaysofandroidai.domain.DeviceInfo
import com.isem.thirtyonedaysofandroidai.domain.GeminiClient
import com.isem.thirtyonedaysofandroidai.domain.GeminiClientFactory
import com.isem.thirtyonedaysofandroidai.domain.HintClient
import com.isem.thirtyonedaysofandroidai.domain.ModelSlot
import com.isem.thirtyonedaysofandroidai.domain.InterviewChatFactory
import com.isem.thirtyonedaysofandroidai.domain.NanoChecker
import com.isem.thirtyonedaysofandroidai.domain.OnDeviceLlm
import com.isem.thirtyonedaysofandroidai.domain.OnDeviceSummarizer
import com.isem.thirtyonedaysofandroidai.domain.QuizSource
import com.isem.thirtyonedaysofandroidai.presentation.bench.BenchViewModel
import com.isem.thirtyonedaysofandroidai.presentation.device.DeviceViewModel
import com.isem.thirtyonedaysofandroidai.presentation.gemini.GeminiViewModel
import com.isem.thirtyonedaysofandroidai.presentation.interview.InterviewViewModel
import com.isem.thirtyonedaysofandroidai.presentation.localchat.LocalChatViewModel
import com.isem.thirtyonedaysofandroidai.presentation.millionaire.QuizViewModel
import com.isem.thirtyonedaysofandroidai.presentation.roast.RoastViewModel
import com.isem.thirtyonedaysofandroidai.presentation.sampling.SamplingViewModel
import com.isem.thirtyonedaysofandroidai.presentation.summary.SummaryViewModel
import kotlinx.coroutines.Dispatchers
import org.koin.android.ext.koin.androidContext
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module
import kotlin.random.Random

/** Firebase-backed implementations of the domain interfaces. */
val dataModule = module {
    // The Gemini chat (Days 1–2) uses the model without a system instruction.
    single<GeminiClient> { FirebaseGeminiClient() }
    // Roast My Code (Day 4): one model per style, each with its own system instruction.
    single { GeminiClientFactory { style -> FirebaseGeminiClient(modelFor(style)) } }
    // Mock Interviewer (Day 5): one model per interview, its system instruction names the topic and level.
    single { InterviewChatFactory { topic, level -> FirebaseInterviewChat(Interview(modelFor(topic, level))) } }
    // AI Millionaire (Day 6): JSON output with a schema for the questions, plain text for the hint.
    single<QuizSource> { FirebaseQuizSource() }
    single<HintClient> { FirebaseHintClient() }
    // Day 7: checked before every request, so offline fails at once.
    single<Connectivity> { AndroidConnectivity(androidContext()) }
    // "Can my phone run AI?" (Day 8): the phone's facts and AICore's answer about Gemini Nano.
    single<DeviceInfo> { AndroidDeviceInfo(androidContext()) }
    single<NanoChecker> { MlKitNanoChecker(androidContext()) }
    // Offline summariser (Day 9): one Nano client per ViewModel, which closes it; the cloud is shared.
    factory<OnDeviceSummarizer> { NanoSummarizer(androidContext()) }
    single<CloudSummarizer> { FirebaseCloudSummarizer() }
    // On-device chat (Day 10): one engine per ViewModel, which closes it. The ViewModel survives a
    // rotation, so the model is not reloaded.
    factory<OnDeviceLlm> { LocalLlm(androidContext()) }
    // Day 11: one model in memory for the whole app, shared by the chat and the bench.
    single { ModelSlot() }
    // Day 12: the model downloads itself in the background with WorkManager.
    single<ModelDownloader> { WorkManagerDownloader(androidContext()) }
    // Day 14: the "Use the cloud" setting, kept with DataStore.
    single<CloudPolicyStore> { DataStoreCloudPolicyStore(androidContext()) }
}

val presentationModule = module {
    viewModel { GeminiViewModel(client = get(), connectivity = get()) }
    viewModel { SamplingViewModel() }
    viewModel { RoastViewModel(clientFactory = get(), connectivity = get()) }
    viewModel { InterviewViewModel(chatFactory = get(), connectivity = get()) }
    viewModel { QuizViewModel(source = get(), hints = get(), connectivity = get(), random = Random.Default, log = { Log.d(QUIZ_TAG, it) }) }
    viewModel { DeviceViewModel(deviceInfo = get(), nanoChecker = get(), background = Dispatchers.IO) }
    viewModel {
        SummaryViewModel(
            nano = get(), cloud = get(), connectivity = get(), background = Dispatchers.IO,
            now = SystemClock::elapsedRealtime, log = { Log.d(SUMMARY_TAG, it) },
        )
    }
    viewModel {
        LocalChatViewModel(
            llm = get(), modelFile = modelFile(androidContext()), background = Dispatchers.IO,
            now = SystemClock::elapsedRealtime, slot = get(), log = { Log.d(LOCAL_TAG, it) },
        )
    }
    // Model bench (Day 11): a new engine per model, closed by bench() before the next one loads.
    viewModel {
        val folder = modelsFolder(androidContext())
        BenchViewModel(
            folder = folder.path, findModels = { findModelFiles(folder) }, newLlm = { get<OnDeviceLlm>() },
            memoryMb = ::pssMb, background = Dispatchers.IO, now = SystemClock::elapsedRealtime,
            slot = get(), log = { Log.d(BENCH_TAG, it) },
        )
    }
    viewModel { ModelSetupViewModel(downloader = get()) }
    // Harness (Day 13): a fresh engine per run, each closed by runHarness before the next one starts.
    viewModel {
        val folder = modelsFolder(androidContext())
        val context = androidContext()
        HarnessViewModel(
            findModels = { findModelFiles(folder) },
            newDeviceEngine = { DeviceEngine(get<OnDeviceLlm>(), it) },
            newCloudEngine = { CloudEngine() },
            // The same name CloudEngine and safeModel() use, debug override included.
            cloudName = modelName(),
            background = Dispatchers.Default,
            now = SystemClock::elapsedRealtime,
            thermal = { thermalStatus(context) },
            slot = get(),
            log = { Log.d(HARNESS_TAG, it) },
        )
    }
    // Routing (Day 14): Day 13's engines behind the router, Gemma 4 E2B on the phone.
    viewModel {
        val context = androidContext()
        val file = modelFile(context)
        RoutingViewModel(
            modelExists = { file.exists() },
            modelReady = get<ModelDownloader>().status.map { it.state is DownloadState.Ready },
            newDeviceEngine = { DeviceEngine(get<OnDeviceLlm>(), ModelFile(file, MODEL.sizeBytes)) },
            cloud = CloudEngine(),
            readConditions = { deviceReady, policy -> readConditions(context, deviceReady, policy) },
            policyStore = get(),
            rules = RoutingRules(),
            background = Dispatchers.Default,
            now = SystemClock::elapsedRealtime,
            slot = get(),
            log = { Log.d(ROUTER_TAG, it) },
        )
    }
}

val appModules = listOf(dataModule, presentationModule)

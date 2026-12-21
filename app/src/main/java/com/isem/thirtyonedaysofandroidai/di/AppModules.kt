package com.isem.thirtyonedaysofandroidai.di

import com.androidengineers.agent_quickstart_android.config.QuickstartConfig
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
import com.isem.thirtyonedaysofandroidai.data.FirebasePhotoReader
import com.isem.thirtyonedaysofandroidai.data.RoomNoteStore
import com.isem.thirtyonedaysofandroidai.data.YAAD_TAG
import com.isem.thirtyonedaysofandroidai.data.openNotesDb
import com.isem.thirtyonedaysofandroidai.data.NotesDb
import com.isem.thirtyonedaysofandroidai.domain.NoteStore
import com.isem.thirtyonedaysofandroidai.domain.PhotoReader
import com.isem.thirtyonedaysofandroidai.presentation.yaad.YaadViewModel
import com.isem.thirtyonedaysofandroidai.presentation.yaad.NoteViewModel
import com.isem.thirtyonedaysofandroidai.presentation.yaad.MeaningLabViewModel
import com.isem.thirtyonedaysofandroidai.presentation.yaad.SearchTestViewModel
import com.isem.thirtyonedaysofandroidai.presentation.yaad.SearchViewModel
import com.isem.thirtyonedaysofandroidai.data.DataStoreChunkSizeStore
import com.isem.thirtyonedaysofandroidai.data.IndexDb
import com.isem.thirtyonedaysofandroidai.data.RoomChunkStore
import com.isem.thirtyonedaysofandroidai.data.RoomProbeStore
import com.isem.thirtyonedaysofandroidai.data.SEARCH_TAG
import com.isem.thirtyonedaysofandroidai.data.WorkManagerIndexScheduler
import com.isem.thirtyonedaysofandroidai.data.openIndexDb
import com.isem.thirtyonedaysofandroidai.domain.ChunkSizeStore
import com.isem.thirtyonedaysofandroidai.domain.ChunkStore
import com.isem.thirtyonedaysofandroidai.domain.IndexScheduler
import com.isem.thirtyonedaysofandroidai.domain.NoteIndex
import com.isem.thirtyonedaysofandroidai.domain.NotesAsker
import com.isem.thirtyonedaysofandroidai.domain.NotesModel
import com.isem.thirtyonedaysofandroidai.data.ASK_TAG
import com.isem.thirtyonedaysofandroidai.data.FirebaseNotesModel
import com.isem.thirtyonedaysofandroidai.presentation.yaad.AskViewModel
import com.isem.thirtyonedaysofandroidai.domain.ProbeStore
import kotlinx.coroutines.flow.first
import com.isem.thirtyonedaysofandroidai.BuildConfig
import com.isem.thirtyonedaysofandroidai.data.EMBED_TAG
import com.isem.thirtyonedaysofandroidai.data.LiteRtEmbedder
import com.isem.thirtyonedaysofandroidai.data.RoomPairStore
import com.isem.thirtyonedaysofandroidai.data.embeddingFile
import com.isem.thirtyonedaysofandroidai.domain.LimitStore
import com.isem.thirtyonedaysofandroidai.domain.PairStore
import com.isem.thirtyonedaysofandroidai.data.DataStoreLimitStore
import com.isem.thirtyonedaysofandroidai.domain.TextEmbedder
import java.time.LocalDate
import java.time.LocalDateTime
import com.isem.thirtyonedaysofandroidai.data.FirebaseToolChatFactory
import com.isem.thirtyonedaysofandroidai.data.RoomTaskStore
import com.isem.thirtyonedaysofandroidai.data.TOOLS_TAG
import com.isem.thirtyonedaysofandroidai.data.WorkManagerReminders
import com.isem.thirtyonedaysofandroidai.domain.CreateTask
import com.isem.thirtyonedaysofandroidai.domain.ReminderScheduler
import com.isem.thirtyonedaysofandroidai.domain.SearchNotes
import com.isem.thirtyonedaysofandroidai.domain.SetReminder
import com.isem.thirtyonedaysofandroidai.domain.TaskStore
import com.isem.thirtyonedaysofandroidai.domain.ToolChatFactory
import com.isem.thirtyonedaysofandroidai.domain.YaadTool
import com.isem.thirtyonedaysofandroidai.presentation.yaad.AssistantViewModel
import com.isem.thirtyonedaysofandroidai.presentation.yaad.TasksViewModel
import com.isem.thirtyonedaysofandroidai.presentation.yaad.GoalsViewModel
import com.isem.thirtyonedaysofandroidai.presentation.yaad.TalkViewModel
import com.isem.thirtyonedaysofandroidai.presentation.yaad.MemoryViewModel
import com.isem.thirtyonedaysofandroidai.data.AGENT_TAG
import com.isem.thirtyonedaysofandroidai.data.DataStoreFactStore
import com.isem.thirtyonedaysofandroidai.data.DataStoreVoiceConsentStore
import com.isem.thirtyonedaysofandroidai.data.PhoneBridge
import com.isem.thirtyonedaysofandroidai.data.TALK_TAG
import com.isem.thirtyonedaysofandroidai.domain.FactStore
import com.isem.thirtyonedaysofandroidai.domain.ToolBridge
import com.isem.thirtyonedaysofandroidai.domain.VoiceConsentStore
import com.isem.thirtyonedaysofandroidai.domain.VoiceRoute

/** Data-layer implementations of the domain interfaces (Firebase, ML Kit, LiteRT-LM, WorkManager, DataStore, Room) and the shared ModelSlot. */
val dataModule = module {
    single<GeminiClient> { FirebaseGeminiClient() }
    single { GeminiClientFactory { style -> FirebaseGeminiClient(modelFor(style)) } }
    single { InterviewChatFactory { topic, level -> FirebaseInterviewChat(Interview(modelFor(topic, level))) } }
    single<QuizSource> { FirebaseQuizSource() }
    single<HintClient> { FirebaseHintClient() }
    single<Connectivity> { AndroidConnectivity(androidContext()) }
    single<DeviceInfo> { AndroidDeviceInfo(androidContext()) }
    single<NanoChecker> { MlKitNanoChecker(androidContext()) }
    factory<OnDeviceSummarizer> { NanoSummarizer(androidContext()) }
    single<CloudSummarizer> { FirebaseCloudSummarizer() }
    factory<OnDeviceLlm> { LocalLlm(androidContext()) }
    single { ModelSlot() }
    single<ModelDownloader> { WorkManagerDownloader(androidContext()) }
    single<CloudPolicyStore> { DataStoreCloudPolicyStore(androidContext()) }
    single { openNotesDb(androidContext()) }
    single<NoteStore> { RoomNoteStore(get<NotesDb>().notes()) }
    single<PhotoReader> { FirebasePhotoReader(androidContext()) }
    single<TextEmbedder> { LiteRtEmbedder(embeddingFile(androidContext()), androidContext().cacheDir) }
    single<PairStore> { RoomPairStore(get<NotesDb>().pairs()) }
    single<LimitStore> { DataStoreLimitStore(androidContext()) }
    single { openIndexDb(androidContext()) }
    single<ChunkStore> { RoomChunkStore(get<IndexDb>().chunks()) }
    single<ChunkSizeStore> { DataStoreChunkSizeStore(androidContext()) }
    single<ProbeStore> { RoomProbeStore(get<NotesDb>().probes()) }
    single<IndexScheduler> { WorkManagerIndexScheduler(androidContext()) }
    single {
        val sizes = get<ChunkSizeStore>()
        NoteIndex(notes = get(), chunks = get(), embedder = get(), chunkSize = { sizes.size.first() })
    }
    single<NotesModel> { FirebaseNotesModel() }
    single {
        NotesAsker(
            index = get(), notes = get(), model = get(), connectivity = get(),
            log = { Log.d(ASK_TAG, it) }, logText = BuildConfig.DEBUG,
        )
    }
    single<TaskStore> { RoomTaskStore(get<NotesDb>().tasks()) }
    single<ReminderScheduler> { WorkManagerReminders(androidContext()) }
    single<ToolChatFactory> { FirebaseToolChatFactory() }
    single<FactStore> { DataStoreFactStore(androidContext()) }
    single<VoiceConsentStore> { DataStoreVoiceConsentStore(androidContext()) }
    single<ToolBridge> { PhoneBridge(QuickstartConfig.backendBaseUrl, log = { Log.d(TALK_TAG, it) }) }
    factory<List<YaadTool>> {
        listOf(
            SearchNotes(index = get(), notes = get(), embedder = get()),
            CreateTask(tasks = get()),
            SetReminder(reminders = get(), now = LocalDateTime::now),
        )
    }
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
    viewModel {
        val folder = modelsFolder(androidContext())
        BenchViewModel(
            folder = folder.path, findModels = { findModelFiles(folder) }, newLlm = { get<OnDeviceLlm>() },
            memoryMb = ::pssMb, background = Dispatchers.IO, now = SystemClock::elapsedRealtime,
            slot = get(), log = { Log.d(BENCH_TAG, it) },
        )
    }
    viewModel { ModelSetupViewModel(downloader = get()) }
    viewModel {
        val folder = modelsFolder(androidContext())
        val context = androidContext()
        HarnessViewModel(
            findModels = { findModelFiles(folder) },
            newDeviceEngine = { DeviceEngine(get<OnDeviceLlm>(), it) },
            newCloudEngine = { CloudEngine() },
            cloudName = modelName(),
            background = Dispatchers.Default,
            now = SystemClock::elapsedRealtime,
            thermal = { thermalStatus(context) },
            slot = get(),
            log = { Log.d(HARNESS_TAG, it) },
        )
    }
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
    viewModel {
        YaadViewModel(
            store = get(), reader = get(), connectivity = get(), today = LocalDate::now,
            savedState = get(), log = { Log.d(YAAD_TAG, it) }, releaseModel = { get<TextEmbedder>().close() },
            scheduler = get(),
        )
    }
    viewModel { (noteId: Long) ->
        NoteViewModel(noteId = noteId, store = get(), embedder = get(), limits = get(), log = { Log.d(EMBED_TAG, it) })
    }
    viewModel {
        MeaningLabViewModel(store = get(), embedder = get(), limits = get(), log = { Log.d(EMBED_TAG, it) }, logText = BuildConfig.DEBUG)
    }
    viewModel { (query: String) ->
        SearchViewModel(index = get(), notes = get(), embedder = get(), scheduler = get(), query = query, log = { Log.d(SEARCH_TAG, it) })
    }
    viewModel { AskViewModel(asker = get(), embedder = get(), scheduler = get()) }
    viewModel {
        AssistantViewModel(
            tools = get(), chats = get(), connectivity = get(), embedder = get(), scheduler = get(),
            now = LocalDateTime::now, log = { Log.d(TOOLS_TAG, it) }, logArgs = BuildConfig.DEBUG,
        )
    }
    viewModel { TasksViewModel(store = get(), today = LocalDate::now) }
    viewModel {
        GoalsViewModel(
            savedState = get(), dayTools = get(), tasks = get(), notes = get(), memory = get(), chats = get(), connectivity = get(),
            embedder = get(), scheduler = get(), now = LocalDateTime::now, log = { Log.d(AGENT_TAG, it) }, logArgs = BuildConfig.DEBUG,
        )
    }
    viewModel { MemoryViewModel(memory = get()) }
    viewModel { (route: VoiceRoute) ->
        TalkViewModel(
            dayTools = get(), tasks = get(), notes = get(), memory = get(), chats = get(), connectivity = get(), consent = get(),
            embedder = get(), scheduler = get(), route = route, bridge = get(), now = LocalDateTime::now,
            log = { Log.d(TALK_TAG, it) }, logText = BuildConfig.DEBUG,
        )
    }
    viewModel {
        SearchTestViewModel(
            index = get(), notes = get(), probes = get(), chunks = get(), chunkSizes = get(), embedder = get(),
            scheduler = get(), now = SystemClock::elapsedRealtime, log = { Log.d(SEARCH_TAG, it) }, logText = BuildConfig.DEBUG,
        )
    }
}

val appModules = listOf(dataModule, presentationModule)

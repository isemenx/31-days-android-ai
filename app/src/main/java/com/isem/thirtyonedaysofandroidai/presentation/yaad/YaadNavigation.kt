package com.isem.thirtyonedaysofandroidai.presentation.yaad

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.scene.DialogSceneStrategy
import androidx.navigation3.ui.NavDisplay
import com.androidengineers.agent_quickstart_android.config.QuickstartConfig
import com.isem.thirtyonedaysofandroidai.domain.EMBEDDING_FILE_NAME
import com.isem.thirtyonedaysofandroidai.domain.SET_REMINDER
import com.isem.thirtyonedaysofandroidai.domain.VoiceRoute
import kotlinx.serialization.Serializable
import org.koin.androidx.compose.koinViewModel
import org.koin.core.parameter.parametersOf
import java.io.File

// Navigation 3 inside the Yaad tab only: the tab row stays as it is, and Yaad, which grows through
// Days 16–21, gets typed screens, its own back stack and system/predictive Back.

/** The Yaad screens. The back stack is saved with the tab, so it survives rotation and process death. */
@Serializable data object NotesKey : NavKey
@Serializable data object ReviewKey : NavKey
@Serializable data class PhotoKey(val path: String) : NavKey
/** A note; [quote] is the words an Ask answer cited, highlighted in the note. */
@Serializable data class NoteKey(val id: Long, val quote: String? = null) : NavKey
@Serializable data object MeaningLabKey : NavKey

/** Search, starting with [query] in the field (Ask's "Search instead" passes the question). */
@Serializable data class SearchKey(val query: String = "") : NavKey
@Serializable data object SearchTestKey : NavKey
@Serializable data object AskKey : NavKey

/** Day 19: the chat where Gemini calls the tools, and the to-do list it writes to. */
@Serializable data object AssistantKey : NavKey
@Serializable data object TasksKey : NavKey

/** Day 20: the agent works towards a goal in steps; Memory lists what it remembers about the user. */
@Serializable data object GoalsKey : NavKey
@Serializable data object MemoryKey : NavKey

@Serializable data object TalkKey : NavKey

/**
 * Opens a note. If it is already on the stack (a note, its similar note, then the first note again),
 * the stack goes back to that entry instead of growing, so Back never shows the same note twice.
 * A note is the same note whatever it highlights: a new [quote] replaces the old one, no quote keeps it.
 */
internal fun MutableList<NavKey>.openNote(id: Long, quote: String? = null) {
    val open = indexOfLast { it is NoteKey && it.id == id }
    if (open < 0) {
        add(NoteKey(id, quote))
        return
    }
    while (size > open + 1) removeAt(lastIndex)
    if (quote != null && this[open] != NoteKey(id, quote)) this[open] = NoteKey(id, quote)
}

@Composable
fun YaadRoot(
    openTasks: Boolean = false,
    onTasksOpened: () -> Unit = {},
    viewModel: YaadViewModel = koinViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current

    // The camera writes into our own file, which must outlive the app being killed while it is open.
    var cameraUri by rememberSaveable { mutableStateOf<String?>(null) }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { taken ->
        val uri = cameraUri
        if (taken && uri != null) viewModel.read(uri, PhotoSource.CAMERA)
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) viewModel.read(uri.toString(), PhotoSource.GALLERY)
    }
    val takePhoto = {
        val uri = snapUri(context)
        cameraUri = uri.toString()
        camera.launch(uri)
    }
    val choosePhoto = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }

    // Day 16: the embedding model closes when Yaad goes to the background or the tab is left.
    val lifecycleOwner = LocalLifecycleOwner.current
    val activity = LocalContext.current as? Activity
    val currentViewModel by rememberUpdatedState(viewModel)
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP && activity?.isChangingConfigurations != true) currentViewModel.onBackground()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            if (activity?.isChangingConfigurations != true) currentViewModel.onBackground()
        }
    }
    val adbCommand = "adb push $EMBEDDING_FILE_NAME /sdcard/Android/data/${context.packageName}/files/"

    val backStack = rememberNavBackStack(NotesKey)
    // The Review screen follows the step: it opens with a result and closes after Save or Discard.
    val reviewing = state.step is YaadStep.Review || state.step is YaadStep.Unreadable
    LaunchedEffect(reviewing) {
        if (reviewing && ReviewKey !in backStack) backStack.add(ReviewKey)
        // After Save or Discard, Review and anything opened from it close; a note opened from the list stays.
        if (!reviewing) {
            val review = backStack.indexOf(ReviewKey)
            if (review >= 0) while (backStack.size > review) backStack.removeAt(backStack.lastIndex)
        }
    }
    // Day 19: a reminder's tap lands on the Tasks screen, above whatever Yaad showed.
    LaunchedEffect(openTasks) {
        if (openTasks) {
            if (backStack.lastOrNull() != TasksKey) backStack.add(TasksKey)
            onTasksOpened()
        }
    }
    val dialogs = remember { DialogSceneStrategy<NavKey>() }

    NavDisplay(
        backStack = backStack,
        // Back on Review is Discard; on the zoomed photo it closes the photo.
        onBack = { if (backStack.lastOrNull() == ReviewKey) viewModel.discard() else backStack.removeLastOrNull() },
        entryDecorators = listOf(
            rememberSaveableStateHolderNavEntryDecorator(),
            rememberViewModelStoreNavEntryDecorator(),
        ),
        sceneStrategies = listOf(dialogs),
        entryProvider = entryProvider {
            entry<NotesKey> {
                NotesScreen(
                    state = state,
                    onTakePhoto = takePhoto,
                    onChoosePhoto = choosePhoto,
                    onRetry = viewModel::retry,
                    onOpenNote = { id -> backStack.openNote(id) },
                    onOpenLab = { backStack.add(MeaningLabKey) },
                    onTypeNote = viewModel::typeNote,
                    onOpenSearch = { backStack.add(SearchKey()) },
                    onOpenAsk = { backStack.add(AskKey) },
                    onOpenAssistant = { backStack.add(AssistantKey) },
                    onOpenGoals = { backStack.add(GoalsKey) },
                    onOpenTalk = { backStack.add(TalkKey) },
                )
            }
            entry<GoalsKey> {
                val goalsViewModel: GoalsViewModel = koinViewModel()
                val goalsState by goalsViewModel.uiState.collectAsStateWithLifecycle()
                val askNotifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
                    goalsViewModel.onNotificationPermission(granted)
                }
                GoalsScreen(
                    state = goalsState,
                    onBack = { backStack.removeLastOrNull() },
                    onOpenMemory = { backStack.add(MemoryKey) },
                    onOpenTasks = { backStack.add(TasksKey) },
                    onDraft = goalsViewModel::onDraft,
                    onStart = goalsViewModel::start,
                    onExample = goalsViewModel::startExample,
                    onStop = goalsViewModel::stop,
                    onAllow = {
                        if (goalsState.pending?.tool == SET_REMINDER && needsNotificationPermission(context)) {
                            askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                        goalsViewModel.answer(allow = true)
                    },
                    onDontAllow = { goalsViewModel.answer(allow = false) },
                )
            }
            entry<TalkKey> {
                val route = if (QuickstartConfig.isConfigured) VoiceRoute.AGORA else VoiceRoute.PHONE
                val talkViewModel: TalkViewModel = koinViewModel { parametersOf(route) }
                val talkState by talkViewModel.uiState.collectAsStateWithLifecycle()
                val askNotifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
                    talkViewModel.onNotificationPermission(granted)
                }
                DisposableEffect(lifecycleOwner) {
                    val observer = LifecycleEventObserver { _, event ->
                        if (event == Lifecycle.Event.ON_STOP && activity?.isChangingConfigurations != true) talkViewModel.endSession()
                    }
                    lifecycleOwner.lifecycle.addObserver(observer)
                    onDispose {
                        lifecycleOwner.lifecycle.removeObserver(observer)
                        if (activity?.isChangingConfigurations != true) talkViewModel.endSession()
                    }
                }
                val resources = context.resources
                val talkScreen: @Composable (VoiceSession?, VoiceActions?) -> Unit = { session, actions ->
                    TalkScreen(
                        state = talkState,
                        route = route,
                        onBack = { backStack.removeLastOrNull() },
                        onOpenTasks = { backStack.add(TasksKey) },
                        onAgree = talkViewModel::agree,
                        onAllow = {
                            if (talkState.pending?.tool == SET_REMINDER && needsNotificationPermission(context)) {
                                askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
                            }
                            talkViewModel.answer(allow = true)
                        },
                        onDontAllow = { talkViewModel.answer(allow = false) },
                        talk = {
                            TalkButton(
                                reply = { heard -> spoken(resources, talkViewModel.reply(heard)) },
                                onFirstSound = talkViewModel::onFirstSound,
                            )
                        },
                        voice = session,
                        voiceActions = actions,
                    )
                }
                if (route == VoiceRoute.AGORA) {
                    VoiceScreen(onChannel = talkViewModel::onChannel) { session, actions -> talkScreen(session, actions) }
                } else {
                    talkScreen(null, null)
                }
            }
            entry<MemoryKey> {
                val memoryViewModel: MemoryViewModel = koinViewModel()
                val memoryState by memoryViewModel.uiState.collectAsStateWithLifecycle()
                MemoryScreen(
                    state = memoryState,
                    onBack = { backStack.removeLastOrNull() },
                    onForget = memoryViewModel::forget,
                    onForgetAll = memoryViewModel::forgetAll,
                )
            }
            entry<AssistantKey> {
                val assistantViewModel: AssistantViewModel = koinViewModel()
                val assistantState by assistantViewModel.uiState.collectAsStateWithLifecycle()
                // Android 13+: the first reminder the user allows asks for the notification permission.
                val askNotifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
                    assistantViewModel.onNotificationPermission(granted)
                }
                AssistantScreen(
                    state = assistantState,
                    onBack = { backStack.removeLastOrNull() },
                    onOpenTasks = { backStack.add(TasksKey) },
                    onDraft = assistantViewModel::onDraft,
                    onSend = assistantViewModel::send,
                    onExample = assistantViewModel::sendExample,
                    onRetry = assistantViewModel::retry,
                    onAllow = {
                        if (assistantState.pending?.tool == SET_REMINDER && needsNotificationPermission(context)) {
                            askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                        assistantViewModel.answer(allow = true)
                    },
                    onDontAllow = { assistantViewModel.answer(allow = false) },
                )
            }
            entry<TasksKey> {
                val tasksViewModel: TasksViewModel = koinViewModel()
                val tasksState by tasksViewModel.uiState.collectAsStateWithLifecycle()
                TasksScreen(state = tasksState, onBack = { backStack.removeLastOrNull() }, onDone = tasksViewModel::setDone)
            }
            entry<AskKey> {
                val askViewModel: AskViewModel = koinViewModel()
                val askState by askViewModel.uiState.collectAsStateWithLifecycle()
                AskScreen(
                    state = askState,
                    adbCommand = adbCommand,
                    onBack = { backStack.removeLastOrNull() },
                    onDraft = askViewModel::onDraft,
                    onSend = askViewModel::send,
                    onExample = askViewModel::askExample,
                    onRetry = askViewModel::retry,
                    onOpenCitation = { citation -> backStack.openNote(citation.source.note.id, citation.quote) },
                    onSearchInstead = { question -> backStack.add(SearchKey(question)) },
                    onCheckModel = askViewModel::checkModel,
                )
            }
            entry<SearchKey> { key ->
                val searchViewModel: SearchViewModel = koinViewModel { parametersOf(key.query) }
                val searchState by searchViewModel.uiState.collectAsStateWithLifecycle()
                SearchScreen(
                    state = searchState,
                    adbCommand = adbCommand,
                    onBack = { backStack.removeLastOrNull() },
                    onQuery = searchViewModel::onQuery,
                    onMode = searchViewModel::onMode,
                    onOpenNote = { id -> backStack.openNote(id) },
                    onOpenTest = { backStack.add(SearchTestKey) },
                    onCheckModel = searchViewModel::checkModel,
                    onRetry = searchViewModel::retry,
                )
            }
            entry<SearchTestKey> {
                val testViewModel: SearchTestViewModel = koinViewModel()
                val testState by testViewModel.uiState.collectAsStateWithLifecycle()
                SearchTestScreen(
                    state = testState,
                    adbCommand = adbCommand,
                    onBack = { backStack.removeLastOrNull() },
                    onQuestion = testViewModel::onQuestion,
                    onPickNote = testViewModel::pickNote,
                    onAdd = testViewModel::add,
                    onDelete = testViewModel::delete,
                    onChunkSize = testViewModel::setChunkSize,
                    onRebuild = testViewModel::rebuild,
                    onRun = testViewModel::run,
                    onCheckModel = testViewModel::checkModel,
                )
            }
            entry<NoteKey> { key ->
                val noteViewModel: NoteViewModel = koinViewModel { parametersOf(key.id) }
                val noteState by noteViewModel.uiState.collectAsStateWithLifecycle()
                NoteScreen(
                    state = noteState,
                    quote = key.quote,
                    adbCommand = adbCommand,
                    onBack = { backStack.removeLastOrNull() },
                    onZoom = { path -> backStack.add(PhotoKey(path)) },
                    onOpenNote = { id -> backStack.openNote(id) },
                    onRefresh = noteViewModel::refresh,
                )
            }
            entry<MeaningLabKey> {
                val labViewModel: MeaningLabViewModel = koinViewModel()
                val labState by labViewModel.uiState.collectAsStateWithLifecycle()
                MeaningLabScreen(
                    state = labState,
                    adbCommand = adbCommand,
                    onBack = { backStack.removeLastOrNull() },
                    onA = labViewModel::onA,
                    onB = labViewModel::onB,
                    onCompare = labViewModel::compare,
                    onRunTestPairs = labViewModel::runTestPairs,
                    onSame = labViewModel::setSame,
                    onClear = labViewModel::clearHistory,
                    onCheckModel = labViewModel::checkModel,
                    onRetry = labViewModel::retry,
                    onLimit = labViewModel::setLimit,
                    onUseSuggestedLimit = labViewModel::useSuggestedLimit,
                    onRescoreAll = labViewModel::rescoreAll,
                )
            }
            entry<ReviewKey> {
                ReviewScreen(
                    step = state.step,
                    sizes = state.sizes,
                    onEdit = viewModel::edit,
                    onSave = viewModel::save,
                    onDiscard = viewModel::discard,
                    onRetake = {
                        viewModel.discard()
                        if (state.lastSource == PhotoSource.GALLERY) choosePhoto() else takePhoto()
                    },
                    onZoom = { path -> backStack.add(PhotoKey(path)) },
                    onCompareSizes = viewModel::compareSizes,
                )
            }
            entry<PhotoKey>(metadata = DialogSceneStrategy.dialog()) { key ->
                PhotoZoom(path = key.path, onClose = { backStack.removeLastOrNull() })
            }
        },
    )
}

/** A file in cacheDir/snaps for the camera, shared through the app's FileProvider. */
private fun snapUri(context: Context): Uri {
    val file = File(File(context.cacheDir, "snaps").apply { mkdirs() }, "snap.jpg")
    return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
}

/** Notifications need the user's yes on Android 13 and newer. */
private fun needsNotificationPermission(context: Context): Boolean =
    Build.VERSION.SDK_INT >= 33 &&
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED

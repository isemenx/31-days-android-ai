package com.isem.thirtyonedaysofandroidai.presentation

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.isem.thirtyonedaysofandroidai.presentation.home.HomeScreen
import com.isem.thirtyonedaysofandroidai.presentation.bench.BenchRoot
import com.isem.thirtyonedaysofandroidai.presentation.device.DeviceRoot
import com.isem.thirtyonedaysofandroidai.presentation.gemini.GeminiRoot
import com.isem.thirtyonedaysofandroidai.presentation.interview.InterviewRoot
import com.isem.thirtyonedaysofandroidai.presentation.localchat.LocalChatRoot
import com.isem.thirtyonedaysofandroidai.presentation.millionaire.MillionaireRoot
import com.isem.thirtyonedaysofandroidai.presentation.roast.RoastRoot
import com.isem.thirtyonedaysofandroidai.presentation.sampling.SamplingRoot
import com.isem.thirtyonedaysofandroidai.presentation.harness.HarnessRoot
import com.isem.thirtyonedaysofandroidai.presentation.routing.RoutingRoot
import com.isem.thirtyonedaysofandroidai.presentation.yaad.YaadRoot
import com.isem.thirtyonedaysofandroidai.presentation.setup.ModelSetupRoot
import com.isem.thirtyonedaysofandroidai.presentation.summary.SummaryRoot
import com.isem.thirtyonedaysofandroidai.presentation.theme.ThirtyOneDaysOfAndroidAITheme
import com.isem.thirtyonedaysofandroidai.domain.OPEN_TASKS_EXTRA
import androidx.compose.runtime.LaunchedEffect

class MainActivity : ComponentActivity() {
    /** A reminder's tap asked for Yaad's Tasks screen (Day 19). Set back to false once it is open. */
    private var openTasks by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Only a fresh start: after rotation or process death the screen it opened is already restored.
        if (savedInstanceState == null) takeOpenTasks(intent)
        setContent {
            ThirtyOneDaysOfAndroidAITheme {
                AppScreens(openTasks = openTasks, onTasksOpened = { openTasks = false })
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        takeOpenTasks(intent)
    }

    private fun takeOpenTasks(intent: Intent?) {
        // A start from Recents replays the task's first intent, extra included: that is no new tap.
        val fromRecents = intent != null && intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0
        if (!fromRecents && intent?.getBooleanExtra(OPEN_TASKS_EXTRA, false) == true) {
            openTasks = true
            intent.removeExtra(OPEN_TASKS_EXTRA)
        }
    }
}

/**
 * Tabs: Home (the start screen with every day), the Gemini chat (Days 1–2), the sampling playground (Day 3),
 * Roast My Code (Day 4), Mock Interviewer (Day 5), AI Millionaire (Day 6), "Can my phone run AI?" (Day 8),
 * the offline summariser (Day 9), the on-device chat (Day 10), the model bench (Day 11), the model download
 * (Day 12), the harness (Day 13), the router (Day 14) and Yaad (Day 15). The app opens on Home.
 */
@Composable
fun AppScreens(openTasks: Boolean = false, onTasksOpened: () -> Unit = {}) {
    var selectedIndex by rememberSaveable { mutableIntStateOf(AppTab.HOME.ordinal) }
    val selected = AppTab.entries[selectedIndex]
    val open = { tab: AppTab -> selectedIndex = tab.ordinal }
    // Day 12's "Start chatting": the chat tab loads the downloaded model as soon as it opens.
    var loadChatOnOpen by rememberSaveable { mutableStateOf(false) }
    // Keeps each tab's saved UI state (typed prompt, scroll) while the other tab is shown.
    val tabStateHolder = rememberSaveableStateHolder()
    // Day 19: a reminder's tap switches to Yaad, which opens its Tasks screen.
    LaunchedEffect(openTasks) { if (openTasks) open(AppTab.YAAD) }
    Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
        Column(modifier = Modifier.padding(innerPadding)) {
            // Scrollable: fixed-width tabs broke labels like "Sampling" across two lines on a phone.
            PrimaryScrollableTabRow(selectedTabIndex = selectedIndex, edgePadding = 0.dp) {
                AppTab.entries.forEach { tab ->
                    Tab(
                        selected = tab == selected,
                        onClick = { open(tab) },
                        text = { Text(stringResource(tab.label)) },
                    )
                }
            }
            tabStateHolder.SaveableStateProvider(key = selected.name) {
                when (selected) {
                    AppTab.HOME -> HomeScreen(onOpen = open)
                    AppTab.GEMINI -> GeminiRoot()
                    AppTab.SAMPLING -> SamplingRoot()
                    AppTab.ROAST -> RoastRoot()
                    AppTab.INTERVIEW -> InterviewRoot()
                    AppTab.MILLIONAIRE -> MillionaireRoot()
                    AppTab.DEVICE -> DeviceRoot()
                    AppTab.SUMMARY -> SummaryRoot()
                    AppTab.LOCAL -> LocalChatRoot(loadOnOpen = loadChatOnOpen, onLoadRequested = { loadChatOnOpen = false })
                    AppTab.BENCH -> BenchRoot()
                    AppTab.SETUP -> ModelSetupRoot(onStartChatting = {
                        loadChatOnOpen = true
                        open(AppTab.LOCAL)
                    })
                    AppTab.HARNESS -> HarnessRoot()
                    AppTab.ROUTING -> RoutingRoot(onOpenModelSetup = { open(AppTab.SETUP) })
                    AppTab.YAAD -> YaadRoot(openTasks = openTasks, onTasksOpened = onTasksOpened)
                }
            }
        }
    }
}

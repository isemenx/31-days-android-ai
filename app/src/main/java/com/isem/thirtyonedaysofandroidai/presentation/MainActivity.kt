package com.isem.thirtyonedaysofandroidai.presentation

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

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            ThirtyOneDaysOfAndroidAITheme {
                AppScreens()
            }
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
fun AppScreens() {
    var selectedIndex by rememberSaveable { mutableIntStateOf(AppTab.HOME.ordinal) }
    val selected = AppTab.entries[selectedIndex]
    val open = { tab: AppTab -> selectedIndex = tab.ordinal }
    // Day 12's "Start chatting": the chat tab loads the downloaded model as soon as it opens.
    var loadChatOnOpen by rememberSaveable { mutableStateOf(false) }
    // Keeps each tab's saved UI state (typed prompt, scroll) while the other tab is shown.
    val tabStateHolder = rememberSaveableStateHolder()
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
                    AppTab.YAAD -> YaadRoot()
                }
            }
        }
    }
}

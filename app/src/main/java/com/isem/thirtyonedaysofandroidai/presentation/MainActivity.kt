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
import com.isem.thirtyonedaysofandroidai.R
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

/** Tabs: the Gemini chat (Days 1–2), the sampling playground (Day 3), Roast My Code (Day 4), Mock Interviewer (Day 5), AI Millionaire (Day 6), "Can my phone run AI?" (Day 8), the offline summariser (Day 9), the on-device chat (Day 10), the model bench (Day 11), the model download (Day 12), the harness (Day 13) and the router (Day 14). */
@Composable
fun AppScreens() {
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    // Day 12's "Start chatting": the chat tab loads the downloaded model as soon as it opens.
    var loadChatOnOpen by rememberSaveable { mutableStateOf(false) }
    // Keeps each tab's saved UI state (typed prompt, scroll) while the other tab is shown.
    val tabStateHolder = rememberSaveableStateHolder()
    Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
        Column(modifier = Modifier.padding(innerPadding)) {
            // Scrollable: fixed-width tabs broke labels like "Sampling" across two lines on a phone.
            PrimaryScrollableTabRow(selectedTabIndex = selectedTab, edgePadding = 0.dp) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text(stringResource(R.string.tab_gemini)) },
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text(stringResource(R.string.tab_sampling)) },
                )
                Tab(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    text = { Text(stringResource(R.string.tab_roast)) },
                )
                Tab(
                    selected = selectedTab == 3,
                    onClick = { selectedTab = 3 },
                    text = { Text(stringResource(R.string.tab_interview)) },
                )
                Tab(
                    selected = selectedTab == 4,
                    onClick = { selectedTab = 4 },
                    text = { Text(stringResource(R.string.tab_millionaire)) },
                )
                Tab(
                    selected = selectedTab == 5,
                    onClick = { selectedTab = 5 },
                    text = { Text(stringResource(R.string.tab_device)) },
                )
                Tab(
                    selected = selectedTab == 6,
                    onClick = { selectedTab = 6 },
                    text = { Text(stringResource(R.string.tab_summary)) },
                )
                Tab(
                    selected = selectedTab == 7,
                    onClick = { selectedTab = 7 },
                    text = { Text(stringResource(R.string.tab_local)) },
                )
                Tab(
                    selected = selectedTab == 8,
                    onClick = { selectedTab = 8 },
                    text = { Text(stringResource(R.string.tab_bench)) },
                )
                Tab(
                    selected = selectedTab == 9,
                    onClick = { selectedTab = 9 },
                    text = { Text(stringResource(R.string.tab_setup)) },
                )
                Tab(
                    selected = selectedTab == 10,
                    onClick = { selectedTab = 10 },
                    text = { Text(stringResource(R.string.tab_harness)) },
                )
                Tab(
                    selected = selectedTab == 11,
                    onClick = { selectedTab = 11 },
                    text = { Text(stringResource(R.string.tab_routing)) },
                )
                Tab(
                    selected = selectedTab == 12,
                    onClick = { selectedTab = 12 },
                    text = { Text(stringResource(R.string.tab_yaad)) },
                )
            }
            tabStateHolder.SaveableStateProvider(key = selectedTab) {
                when (selectedTab) {
                    0 -> GeminiRoot()
                    1 -> SamplingRoot()
                    2 -> RoastRoot()
                    3 -> InterviewRoot()
                    4 -> MillionaireRoot()
                    5 -> DeviceRoot()
                    6 -> SummaryRoot()
                    7 -> LocalChatRoot(loadOnOpen = loadChatOnOpen, onLoadRequested = { loadChatOnOpen = false })
                    8 -> BenchRoot()
                    9 -> ModelSetupRoot(onStartChatting = {
                        loadChatOnOpen = true
                        selectedTab = 7
                    })
                    10 -> HarnessRoot()
                    11 -> RoutingRoot(onOpenModelSetup = { selectedTab = 9 })
                    else -> YaadRoot()
                }
            }
        }
    }
}

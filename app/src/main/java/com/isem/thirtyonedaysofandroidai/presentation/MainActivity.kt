package com.isem.thirtyonedaysofandroidai.presentation

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.isem.thirtyonedaysofandroidai.R
import com.isem.thirtyonedaysofandroidai.presentation.gemini.GeminiRoot
import com.isem.thirtyonedaysofandroidai.presentation.roast.RoastRoot
import com.isem.thirtyonedaysofandroidai.presentation.sampling.SamplingRoot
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

/** Tabs: the Gemini chat (Days 1–2), the sampling playground (Day 3) and Roast My Code (Day 4). */
@Composable
fun AppScreens() {
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    // Keeps each tab's saved UI state (typed prompt, scroll) while the other tab is shown.
    val tabStateHolder = rememberSaveableStateHolder()
    Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
        Column(modifier = Modifier.padding(innerPadding)) {
            PrimaryTabRow(selectedTabIndex = selectedTab) {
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
            }
            tabStateHolder.SaveableStateProvider(key = selectedTab) {
                when (selectedTab) {
                    0 -> GeminiRoot()
                    1 -> SamplingRoot()
                    else -> RoastRoot()
                }
            }
        }
    }
}

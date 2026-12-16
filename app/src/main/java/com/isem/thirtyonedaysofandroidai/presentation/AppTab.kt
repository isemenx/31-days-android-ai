package com.isem.thirtyonedaysofandroidai.presentation

import androidx.annotation.StringRes
import com.isem.thirtyonedaysofandroidai.R

/** The tabs in the order of the tab row. Jumps between tabs use these names, so a new tab never shifts an index by hand. */
enum class AppTab(@param:StringRes val label: Int) {
    HOME(R.string.tab_home),
    GEMINI(R.string.tab_gemini),
    SAMPLING(R.string.tab_sampling),
    ROAST(R.string.tab_roast),
    INTERVIEW(R.string.tab_interview),
    MILLIONAIRE(R.string.tab_millionaire),
    DEVICE(R.string.tab_device),
    SUMMARY(R.string.tab_summary),
    LOCAL(R.string.tab_local),
    BENCH(R.string.tab_bench),
    SETUP(R.string.tab_setup),
    HARNESS(R.string.tab_harness),
    ROUTING(R.string.tab_routing),
    YAAD(R.string.tab_yaad),
}

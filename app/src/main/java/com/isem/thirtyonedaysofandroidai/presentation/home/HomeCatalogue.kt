package com.isem.thirtyonedaysofandroidai.presentation.home

import androidx.annotation.StringRes
import com.isem.thirtyonedaysofandroidai.R
import com.isem.thirtyonedaysofandroidai.presentation.AppTab

/**
 * One row on Home: a course day (Days 1–2 share the Gemini tab, so they share a row).
 * [tab] is where it lives in the app; Day 7 has none ([done] without a tab) because it changed every tab.
 * Yaad grows over Days 15–21, so each of those days opens the same tab from its own row.
 */
data class CourseDay(
    val days: IntRange,
    @param:StringRes val title: Int,
    @param:StringRes val tags: Int? = null,
    val tab: AppTab? = null,
    val done: Boolean = tab != null,
) {
    /** "1–2" or "15", as the row's number. */
    val label: String get() = if (days.first == days.last) "${days.first}" else "${days.first}–${days.last}"
    val shipDay: Boolean get() = days.last in SHIP_DAYS
}

/** A group of days as the course site groups them, with what it ships. */
data class CourseGroup(
    @param:StringRes val name: Int,
    @param:StringRes val ships: Int,
    val days: List<CourseDay>,
) {
    val total: Int get() = days.sumOf { it.days.count() }
    val done: Int get() = days.filter { it.done }.sumOf { it.days.count() }
}

const val COURSE_DAYS = 31
val SHIP_DAYS = setOf(7, 14, 21, 28, 31)

private fun day(n: Int, @StringRes title: Int) = CourseDay(n..n, title)

/** The 31 days of androidengineers.in/31-days-android-ai, in the site's five groups. */
val COURSE: List<CourseGroup> = listOf(
    CourseGroup(
        R.string.home_week_1, R.string.home_ships_1,
        listOf(
            CourseDay(1..2, R.string.home_day_1_2, R.string.home_tags_1_2, AppTab.GEMINI),
            CourseDay(3..3, R.string.home_day_3, R.string.home_tags_3, AppTab.SAMPLING),
            CourseDay(4..4, R.string.home_day_4, R.string.home_tags_4, AppTab.ROAST),
            CourseDay(5..5, R.string.home_day_5, R.string.home_tags_5, AppTab.INTERVIEW),
            CourseDay(6..6, R.string.home_day_6, R.string.home_tags_6, AppTab.MILLIONAIRE),
            CourseDay(7..7, R.string.home_day_7, R.string.home_tags_7, tab = null, done = true),
        ),
    ),
    CourseGroup(
        R.string.home_week_2, R.string.home_ships_2,
        listOf(
            CourseDay(8..8, R.string.home_day_8, R.string.home_tags_8, AppTab.DEVICE),
            CourseDay(9..9, R.string.home_day_9, R.string.home_tags_9, AppTab.SUMMARY),
            CourseDay(10..10, R.string.home_day_10, R.string.home_tags_10, AppTab.LOCAL),
            CourseDay(11..11, R.string.home_day_11, R.string.home_tags_11, AppTab.BENCH),
            CourseDay(12..12, R.string.home_day_12, R.string.home_tags_12, AppTab.SETUP),
            CourseDay(13..13, R.string.home_day_13, R.string.home_tags_13, AppTab.HARNESS),
            CourseDay(14..14, R.string.home_day_14, R.string.home_tags_14, AppTab.ROUTING),
        ),
    ),
    CourseGroup(
        R.string.home_week_3, R.string.home_ships_3,
        listOf(
            CourseDay(15..15, R.string.home_day_15, R.string.home_tags_15, AppTab.YAAD),
            CourseDay(16..16, R.string.home_day_16, R.string.home_tags_16, AppTab.YAAD),
            CourseDay(17..17, R.string.home_day_17, R.string.home_tags_17, AppTab.YAAD),
            CourseDay(18..18, R.string.home_day_18, R.string.home_tags_18, AppTab.YAAD),
            CourseDay(19..19, R.string.home_day_19, R.string.home_tags_19, AppTab.YAAD),
            CourseDay(20..20, R.string.home_day_20, R.string.home_tags_20, AppTab.YAAD),
            CourseDay(21..21, R.string.home_day_21, R.string.home_tags_21, AppTab.YAAD),
        ),
    ),
    CourseGroup(
        R.string.home_week_4, R.string.home_ships_4,
        listOf(
            day(22, R.string.home_day_22),
            day(23, R.string.home_day_23),
            day(24, R.string.home_day_24),
            day(25, R.string.home_day_25),
            day(26, R.string.home_day_26),
            day(27, R.string.home_day_27),
            day(28, R.string.home_day_28),
        ),
    ),
    CourseGroup(
        R.string.home_final, R.string.home_ships_final,
        listOf(
            day(29, R.string.home_day_29),
            day(30, R.string.home_day_30),
            day(31, R.string.home_day_31),
        ),
    ),
)

/** Days finished so far: the last day of the last row that has a tab or is marked done. */
val DAYS_DONE: Int = COURSE.flatMap { it.days }.filter { it.done }.maxOf { it.days.last }

/** The newest day with a tab, for Continue and the "New" label. */
val NEWEST: CourseDay = COURSE.flatMap { it.days }.last { it.tab != null }

/** The group the next day belongs to, or the last one once every day is done. */
val CURRENT_GROUP: CourseGroup = COURSE.firstOrNull { group -> group.days.any { !it.done } } ?: COURSE.last()

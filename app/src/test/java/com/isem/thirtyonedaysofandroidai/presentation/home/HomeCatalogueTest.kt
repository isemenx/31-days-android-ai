package com.isem.thirtyonedaysofandroidai.presentation.home

import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isNull
import assertk.assertions.isTrue
import com.isem.thirtyonedaysofandroidai.R
import com.isem.thirtyonedaysofandroidai.presentation.AppTab
import org.junit.jupiter.api.Test

class HomeCatalogueTest {
    private val rows = COURSE.flatMap { it.days }

    @Test
    fun `every course day appears exactly once`() {
        assertThat(rows.flatMap { it.days.toList() }).isEqualTo((1..COURSE_DAYS).toList())
    }

    @Test
    fun `every tab but Home is opened by a row`() {
        val tabs = rows.mapNotNull { it.tab }.toSet()
        assertThat(tabs.sorted()).isEqualTo(AppTab.entries.filter { it != AppTab.HOME })
    }

    @Test
    fun `only Yaad is opened by more than one row, and only by Week 3 days`() {
        val shared = rows.filter { it.tab != null }.groupBy { it.tab }.filterValues { it.size > 1 }
        assertThat(shared.keys.toList()).containsExactly(AppTab.YAAD)
        assertThat(shared.getValue(AppTab.YAAD).all { it.days.first in 15..21 }).isTrue()
    }

    @Test
    fun `groups follow the course site`() {
        assertThat(COURSE.map { it.total }).containsExactly(7, 7, 7, 7, 3)
        assertThat(COURSE.map { it.done }).containsExactly(7, 7, 2, 0, 0)
    }

    @Test
    fun `ship days are the last day of each group`() {
        assertThat(rows.filter { it.shipDay }.map { it.days.last }).containsExactly(7, 14, 21, 28, 31)
        assertThat(COURSE.map { it.days.last().shipDay }).containsExactly(true, true, true, true, true)
    }

    @Test
    fun `progress counts Day 7 as done although it has no tab`() {
        val day7 = rows.single { 7 in it.days }
        assertThat(day7.tab).isNull()
        assertThat(day7.done).isTrue()
        assertThat(DAYS_DONE).isEqualTo(16)
    }

    @Test
    fun `newest day is Day 16 and the current group is Week 3`() {
        assertThat(NEWEST.label).isEqualTo("16")
        assertThat(NEWEST.tab).isEqualTo(AppTab.YAAD)
        assertThat(CURRENT_GROUP.name).isEqualTo(R.string.home_week_3)
    }

    @Test
    fun `future days are not done and open nothing`() {
        val future = rows.filter { it.days.first > 16 }
        assertThat(future.size).isEqualTo(15)
        assertThat(future.any { it.done || it.tab != null }).isFalse()
    }

    @Test
    fun `Days 1 and 2 share one row labelled 1–2`() {
        assertThat(rows.first().label).isEqualTo("1–2")
        assertThat(rows.first().days.count()).isEqualTo(2)
    }
}

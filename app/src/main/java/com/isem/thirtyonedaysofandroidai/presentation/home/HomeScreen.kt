package com.isem.thirtyonedaysofandroidai.presentation.home

import android.content.res.Configuration
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.isem.thirtyonedaysofandroidai.R
import com.isem.thirtyonedaysofandroidai.presentation.AppTab
import com.isem.thirtyonedaysofandroidai.presentation.components.AppCard
import com.isem.thirtyonedaysofandroidai.presentation.components.AppLabel
import com.isem.thirtyonedaysofandroidai.presentation.components.TonalButton
import com.isem.thirtyonedaysofandroidai.presentation.theme.Amber
import com.isem.thirtyonedaysofandroidai.presentation.theme.AmberLight
import com.isem.thirtyonedaysofandroidai.presentation.theme.BannerMuted
import com.isem.thirtyonedaysofandroidai.presentation.theme.Blue
import com.isem.thirtyonedaysofandroidai.presentation.theme.BlueLight
import com.isem.thirtyonedaysofandroidai.presentation.theme.Green
import com.isem.thirtyonedaysofandroidai.presentation.theme.GreenLight
import com.isem.thirtyonedaysofandroidai.presentation.theme.Ink
import com.isem.thirtyonedaysofandroidai.presentation.theme.Mint
import com.isem.thirtyonedaysofandroidai.presentation.theme.Night
import com.isem.thirtyonedaysofandroidai.presentation.theme.NightHigh
import com.isem.thirtyonedaysofandroidai.presentation.theme.NightText
import com.isem.thirtyonedaysofandroidai.presentation.theme.Paper
import com.isem.thirtyonedaysofandroidai.presentation.theme.Rust
import com.isem.thirtyonedaysofandroidai.presentation.theme.RustLight
import com.isem.thirtyonedaysofandroidai.presentation.theme.ThirtyOneDaysOfAndroidAITheme

/**
 * The start screen: a progress card in the README banner's look, then every course day in the site's
 * five groups. A row with a tab opens it through [onOpen]; future days are shown but do nothing.
 * One column on a phone, two on a wide window.
 */
@Composable
fun HomeScreen(onOpen: (AppTab) -> Unit, modifier: Modifier = Modifier) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 320.dp),
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item(key = "progress", span = { GridItemSpan(maxLineSpan) }) {
            ProgressCard(onContinue = { NEWEST.tab?.let(onOpen) })
        }
        COURSE.forEachIndexed { index, group ->
            item(key = "group-$index", span = { GridItemSpan(maxLineSpan) }) {
                GroupHeader(group, modifier = Modifier.padding(top = 16.dp, bottom = 4.dp))
            }
            items(group.days, key = { "day-${it.days.first}" }) { day ->
                DayRow(day = day, colors = groupColors(index), isNew = day == NEWEST, onOpen = onOpen)
            }
        }
    }
}

/** The banner's card: hashtag, title, the current group, "15 / 31 days", 31 cells and Continue. */
@Composable
private fun ProgressCard(onContinue: () -> Unit, modifier: Modifier = Modifier) {
    val dark = isDark()
    val card = if (dark) NightHigh else Ink
    AppCard(
        modifier = modifier.fillMaxWidth(),
        borderColor = card,
        containerColor = card,
        contentPadding = PaddingValues(0.dp),
    ) {
        CompositionLocalProvider(LocalContentColor provides Paper) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    stringResource(R.string.home_hashtag),
                    style = MaterialTheme.typography.labelLarge,
                    color = Mint,
                    fontWeight = FontWeight.Bold,
                )
                Text(stringResource(R.string.home_title), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Text(stringResource(R.string.home_subtitle), style = MaterialTheme.typography.bodyMedium, color = BannerMuted)
                Row(modifier = Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.Bottom) {
                    Text(
                        stringResource(CURRENT_GROUP.name),
                        style = MaterialTheme.typography.bodyMedium,
                        color = BannerMuted,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        stringResource(R.string.home_progress, DAYS_DONE, COURSE_DAYS),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                    )
                }
                DayCells(
                    done = DAYS_DONE,
                    modifier = Modifier.padding(top = 6.dp, bottom = 12.dp),
                )
                NEWEST.tab?.let { tab ->
                    TonalButton(
                        onClick = onContinue,
                        icon = painterResource(R.drawable.ic_arrow_forward),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(stringResource(R.string.home_continue, NEWEST.label, stringResource(tab.label)))
                    }
                }
            }
        }
    }
}

/** 31 small squares like the banner's: filled for a done day. Decorative: the text above says the same. */
@Composable
private fun DayCells(done: Int, modifier: Modifier = Modifier) {
    FlowRow(
        modifier = modifier.clearAndSetSemantics { },
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp),
        maxItemsInEachRow = 11,
    ) {
        repeat(COURSE_DAYS) { index ->
            val shape = RoundedCornerShape(4.dp)
            Box(
                modifier = if (index < done) {
                    Modifier.size(14.dp).background(Mint, shape)
                } else {
                    Modifier.size(14.dp).border(BorderStroke(1.dp, Paper.copy(alpha = 0.35f)), shape)
                },
            )
        }
    }
}

@Composable
private fun GroupHeader(group: CourseGroup, modifier: Modifier = Modifier) {
    Column(modifier = modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                stringResource(group.name),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
            )
            Text(
                stringResource(R.string.home_group_progress, group.done, group.total),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(
            stringResource(R.string.home_you_ship, stringResource(group.ships)),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** A day: its number in the group's colour, the course title, where it lives and its topics. */
@Composable
private fun DayRow(day: CourseDay, colors: DayColors, isNew: Boolean, onOpen: (AppTab) -> Unit, modifier: Modifier = Modifier) {
    val tab = day.tab
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    AppCard(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(12.dp),
        borderColor = if (day.done) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.outlineVariant,
        containerColor = if (day.done) MaterialTheme.colorScheme.surfaceContainerLowest else Color.Transparent,
        onClick = tab?.let { { onOpen(it) } },
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            DayNumber(day, colors)
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    itemVerticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        stringResource(day.title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (day.done) MaterialTheme.colorScheme.onSurface else muted,
                    )
                    if (isNew) {
                        AppLabel(
                            stringResource(R.string.home_new),
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            horizontalPadding = 10.dp,
                        )
                    }
                    if (day.shipDay) {
                        AppLabel(
                            stringResource(R.string.home_ship_day),
                            containerColor = Color.Transparent,
                            contentColor = MaterialTheme.colorScheme.onSurface,
                            borderColor = MaterialTheme.colorScheme.outline,
                            horizontalPadding = 10.dp,
                        )
                    }
                }
                val where = when {
                    tab != null -> stringResource(tab.label)
                    day.done -> stringResource(R.string.home_every_tab)
                    else -> null
                }
                val tags = day.tags?.let { stringResource(it) }
                Text(
                    text = if (where == null) {
                        buildAnnotatedString { append(stringResource(R.string.home_not_yet)) }
                    } else {
                        buildAnnotatedString {
                            append(where)
                            if (tags != null) {
                                append(" · ")
                                withStyle(SpanStyle(fontWeight = FontWeight.Medium)) { append(tags) }
                            }
                        }
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = muted,
                )
            }
            if (tab != null) {
                Icon(painterResource(R.drawable.ic_chevron_right), contentDescription = null, tint = muted)
            }
        }
    }
}

/** The day's number in a circle: filled for a done day, dashed for one still to come. */
@Composable
private fun DayNumber(day: CourseDay, colors: DayColors) {
    val description = stringResource(R.string.home_day_cd, day.label)
    val dashColor = MaterialTheme.colorScheme.outline
    val shape = Modifier.defaultMinSize(minWidth = 40.dp, minHeight = 40.dp)
    Box(
        modifier = if (day.done) {
            shape.background(colors.circle, CircleShape)
        } else {
            shape.drawBehind {
                val stroke = 1.5.dp.toPx()
                drawCircle(
                    color = dashColor,
                    radius = size.minDimension / 2 - stroke,
                    style = Stroke(width = stroke, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx()))),
                )
            }
        }.clearAndSetSemantics { contentDescription = description }.padding(horizontal = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            day.label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = if (day.done) colors.number else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private data class DayColors(val circle: Color, val number: Color)

/** One colour per group, as in the README's week strips: green, blue, rust, amber, then ink for the last days. */
@Composable
private fun groupColors(index: Int): DayColors {
    val dark = isDark()
    val circle = when (index) {
        0 -> if (dark) GreenLight else Green
        1 -> if (dark) BlueLight else Blue
        2 -> if (dark) RustLight else Rust
        3 -> if (dark) AmberLight else Amber
        else -> if (dark) NightText else Ink
    }
    return DayColors(circle = circle, number = if (dark) Night else Paper)
}

@Composable
private fun isDark(): Boolean = MaterialTheme.colorScheme.surface.luminance() < 0.5f

@Preview(name = "Home", showBackground = true, heightDp = 1400)
@Preview(name = "Home, dark", showBackground = true, heightDp = 1400, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun HomePreview() {
    ThirtyOneDaysOfAndroidAITheme { Surface { HomeScreen(onOpen = {}) } }
}

@Preview(name = "Home, wide", showBackground = true, widthDp = 840, heightDp = 1000)
@Composable
private fun HomeWidePreview() {
    ThirtyOneDaysOfAndroidAITheme { Surface { HomeScreen(onOpen = {}) } }
}

@Preview(name = "Home, narrow, large font", showBackground = true, widthDp = 320, heightDp = 1400, fontScale = 1.5f)
@Composable
private fun HomeLargeFontPreview() {
    ThirtyOneDaysOfAndroidAITheme { Surface { HomeScreen(onOpen = {}) } }
}

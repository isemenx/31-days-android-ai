package com.isem.thirtyonedaysofandroidai.presentation.millionaire

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

// The AI Millionaire tab has its own "TV quiz show" palette (Day 6 design). The rest of the app
// keeps the notebook theme; inside the tab the shared components pick these colours up.
private val Navy = Color(0xFF0B1D3A)
private val NavyCard = Color(0xFF13294B)
private val NavyLine = Color(0xFF2C4670)
private val NavyRaised = Color(0xFF1A3157)
private val Gold = Color(0xFFF2C14E)
private val Mist = Color(0xFFA9B8CF)
private val Correct = Color(0xFF2E9E62)
private val Wrong = Color(0xFFD9534F)

// Light: the same navy as ink on a pale blue-grey stage. Gold text needs a deeper shade on light
// backgrounds to stay readable; the gold buttons keep the bright gold with navy text.
private val Stage = Color(0xFFF3F5FA)
private val StageLine = Color(0xFFC9D3E3)
private val StageRaised = Color(0xFFE6EBF3)
private val DeepGold = Color(0xFF8A6100)
private val Slate = Color(0xFF4A5B78)

/** Colours the Material scheme has no slot for. */
@Immutable
data class MillionaireColors(
    /** Prize amounts, option letters and ladder steps already climbed. */
    val prize: Color,
    /** Fill of the gold buttons, in both themes. */
    val gold: Color,
    val onGold: Color,
    val correct: Color,
    val wrong: Color,
    val onAnswer: Color,
    /** The ladder step being played, and the ones still ahead. */
    val ladderCurrent: Color,
    val ladderAhead: Color,
)

private val DarkColors = MillionaireColors(
    prize = Gold,
    gold = Gold,
    onGold = Navy,
    correct = Correct,
    wrong = Wrong,
    onAnswer = Color.White,
    ladderCurrent = Color.White,
    ladderAhead = NavyLine,
)

private val LightColors = DarkColors.copy(
    prize = DeepGold,
    ladderCurrent = Navy,
    ladderAhead = StageLine,
)

private val DarkScheme = darkColorScheme(
    primary = Gold,
    onPrimary = Navy,
    secondary = Gold,
    onSecondary = Navy,
    background = Navy,
    onBackground = Color.White,
    surface = Navy,
    onSurface = Color.White,
    // Not NavyCard: Surface picks its content colour by matching the fill against the scheme,
    // and a card that matched surfaceVariant would get the muted onSurfaceVariant text.
    surfaceVariant = NavyRaised,
    onSurfaceVariant = Mist,
    surfaceContainerLowest = NavyCard,
    surfaceContainerLow = Navy,
    surfaceContainer = NavyCard,
    surfaceContainerHigh = NavyCard,
    surfaceContainerHighest = NavyLine,
    outline = NavyLine,
    outlineVariant = NavyLine,
    error = Wrong,
    onError = Color.White,
)

private val LightScheme = lightColorScheme(
    primary = DeepGold,
    onPrimary = Color.White,
    secondary = DeepGold,
    onSecondary = Color.White,
    background = Stage,
    onBackground = Navy,
    surface = Stage,
    onSurface = Navy,
    surfaceVariant = StageRaised,
    onSurfaceVariant = Slate,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Stage,
    surfaceContainer = Color.White,
    surfaceContainerHigh = Color.White,
    surfaceContainerHighest = StageLine,
    outline = StageLine,
    outlineVariant = StageLine,
    error = Wrong,
    onError = Color.White,
)

val LocalMillionaireColors = staticCompositionLocalOf { DarkColors }

/** Wraps the tab in the quiz show palette, light or dark, keeping the app's typography. */
@Composable
fun MillionaireTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    CompositionLocalProvider(LocalMillionaireColors provides if (darkTheme) DarkColors else LightColors) {
        MaterialTheme(
            colorScheme = if (darkTheme) DarkScheme else LightScheme,
            typography = MaterialTheme.typography,
            content = content,
        )
    }
}

/** Shortcut for the colours above. */
val MillionaireTheme.colors: MillionaireColors
    @Composable get() = LocalMillionaireColors.current

object MillionaireTheme

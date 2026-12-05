package com.isem.thirtyonedaysofandroidai.presentation.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val LightColorScheme = lightColorScheme(
    primary = Green,
    onPrimary = Color.White,
    primaryContainer = GreenContainer,
    onPrimaryContainer = OnGreenContainer,
    secondary = Blue,
    onSecondary = Color.White,
    secondaryContainer = BlueContainer,
    onSecondaryContainer = OnBlueContainer,
    tertiary = Blue,
    onTertiary = Color.White,
    tertiaryContainer = BlueContainer,
    onTertiaryContainer = OnBlueContainer,
    error = Rust,
    onError = Color.White,
    errorContainer = RustContainer,
    onErrorContainer = OnRustContainer,
    background = Paper,
    onBackground = Ink,
    surface = Paper,
    onSurface = Ink,
    surfaceVariant = PaperDeep,
    onSurfaceVariant = InkMuted,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Paper,
    surfaceContainer = PaperDeep,
    surfaceContainerHigh = PaperDeep,
    surfaceContainerHighest = PaperDeeper,
    // Card borders (#C5CDC9) and empty progress steps (#D5DBD7) from the Day 5 design.
    outline = PaperLine,
    outlineVariant = PaperTrack,
)

private val DarkColorScheme = darkColorScheme(
    primary = GreenLight,
    onPrimary = OnGreenLight,
    primaryContainer = GreenDarkContainer,
    onPrimaryContainer = GreenContainer,
    secondary = BlueLight,
    onSecondary = OnBlueLight,
    secondaryContainer = BlueDarkContainer,
    onSecondaryContainer = BlueContainer,
    tertiary = BlueLight,
    onTertiary = OnBlueLight,
    tertiaryContainer = BlueDarkContainer,
    onTertiaryContainer = BlueContainer,
    error = RustLight,
    onError = OnRustLight,
    errorContainer = RustDarkContainer,
    onErrorContainer = RustContainer,
    background = Night,
    onBackground = NightText,
    surface = Night,
    onSurface = NightText,
    surfaceVariant = NightRaised,
    onSurfaceVariant = NightMuted,
    // Cards sit one step above the background, like the white cards on paper in light mode.
    surfaceContainerLowest = NightRaised,
    surfaceContainerLow = Night,
    surfaceContainer = NightRaised,
    surfaceContainerHigh = NightRaised,
    surfaceContainerHighest = NightHigh,
    outline = NightLine,
    outlineVariant = NightHigh,
)

/**
 * The "notebook" theme (Day 5) for the whole app, light and dark. Dynamic colour is off on
 * purpose: the palette is part of the design, so Android 12+ wallpaper colours don't replace it.
 */
@Composable
fun ThirtyOneDaysOfAndroidAITheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme,
        typography = Typography,
        content = content,
    )
}

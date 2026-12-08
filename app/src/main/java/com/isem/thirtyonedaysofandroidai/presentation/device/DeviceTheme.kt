package com.isem.thirtyonedaysofandroidai.presentation.device

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

// The Device tab has its own "circuit board" palette (Day 8), like the Millionaire tab (Day 6):
// graphite board, Android mint as the accent and traffic-light colours for the verdicts.
private val Board = Color(0xFF10161C)
private val BoardCard = Color(0xFF18222B)
private val BoardRaised = Color(0xFF1F2B36)
private val BoardLine = Color(0xFF2A3742)
private val Mint = Color(0xFF3DDC84)
private val Mist = Color(0xFFA9B6C2)
private val Green = Color(0xFF2E9E62)
private val Amber = Color(0xFFF2A93B)
private val Red = Color(0xFFD9534F)
private val Grey = Color(0xFF8A97A3)

// Light: the same board colour as ink on pale paper. Mint and amber are too light for text on
// white, so text uses deeper shades; the filled chips and badge keep the bright ones.
private val Paper = Color(0xFFF4F7F6)
private val PaperRaised = Color(0xFFE7ECEB)
private val PaperLine = Color(0xFFCBD5DC)
private val DeepMint = Color(0xFF157447)
private val Slate = Color(0xFF5B6873)

/** Colours the Material scheme has no slot for. */
@Immutable
data class DeviceColors(
    /** Brand line, GB numbers and the biggest model that fits. */
    val accent: Color,
    val fits: Color,
    val tight: Color,
    val noRoom: Color,
    val unavailable: Color,
    /** Text on a filled fits / no room / unavailable chip or badge. */
    val onStatus: Color,
    /** Text on the amber chip or badge: white on amber is unreadable. */
    val onTight: Color,
)

private val DarkColors = DeviceColors(
    accent = Mint,
    fits = Green,
    tight = Amber,
    noRoom = Red,
    unavailable = Grey,
    onStatus = Color.White,
    onTight = Board,
)

private val LightColors = DarkColors.copy(accent = DeepMint, unavailable = Slate)

private val DarkScheme = darkColorScheme(
    primary = Mint,
    onPrimary = Board,
    secondary = Mint,
    onSecondary = Board,
    background = Board,
    onBackground = Color.White,
    surface = Board,
    onSurface = Color.White,
    // Not BoardCard: Surface picks its content colour by matching the fill against the scheme,
    // and a card that matched surfaceVariant would get the muted onSurfaceVariant text.
    surfaceVariant = BoardRaised,
    onSurfaceVariant = Mist,
    surfaceContainerLowest = BoardCard,
    surfaceContainerLow = Board,
    surfaceContainer = BoardCard,
    surfaceContainerHigh = BoardCard,
    surfaceContainerHighest = BoardLine,
    outline = BoardLine,
    outlineVariant = BoardLine,
    error = Red,
    onError = Color.White,
)

private val LightScheme = lightColorScheme(
    primary = DeepMint,
    onPrimary = Color.White,
    secondary = DeepMint,
    onSecondary = Color.White,
    background = Paper,
    onBackground = Board,
    surface = Paper,
    onSurface = Board,
    surfaceVariant = PaperRaised,
    onSurfaceVariant = Slate,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Paper,
    surfaceContainer = Color.White,
    surfaceContainerHigh = Color.White,
    surfaceContainerHighest = PaperLine,
    outline = PaperLine,
    outlineVariant = PaperLine,
    error = Red,
    onError = Color.White,
)

val LocalDeviceColors = staticCompositionLocalOf { DarkColors }

/** Wraps the tab in the circuit board palette, light or dark, keeping the app's typography. */
@Composable
fun DeviceTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    CompositionLocalProvider(LocalDeviceColors provides if (darkTheme) DarkColors else LightColors) {
        MaterialTheme(
            colorScheme = if (darkTheme) DarkScheme else LightScheme,
            typography = MaterialTheme.typography,
            content = content,
        )
    }
}

/** Shortcut for the colours above. */
val DeviceTheme.colors: DeviceColors
    @Composable get() = LocalDeviceColors.current

object DeviceTheme

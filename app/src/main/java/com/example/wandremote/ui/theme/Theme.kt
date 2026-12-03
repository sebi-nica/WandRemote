package com.example.wandremote.ui.theme

import android.os.Build
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.example.wandremote.settings.AppTheme

// The original look; everything not listed keeps the Material defaults, as before.
private val DarkColors = darkColorScheme(
    primary = Indigo80,
    secondary = IndigoGrey80,
    tertiary = Teal80,
)

private val LightColors = lightColorScheme(
    primary = Indigo40,
    secondary = IndigoGrey40,
    tertiary = Teal40,
    background = LightBackground,
    surface = LightBackground,
    onBackground = LightOnSurface,
    onSurface = LightOnSurface,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightOnSurfaceVariant,
    surfaceContainerLowest = LightSurfaceContainerLowest,
    surfaceContainerLow = LightSurfaceContainerLow,
    surfaceContainer = LightSurfaceContainer,
    surfaceContainerHigh = LightSurfaceContainerHigh,
    surfaceContainerHighest = LightSurfaceContainerHighest,
    outline = LightOutline,
    outlineVariant = LightOutlineVariant,
    primaryContainer = LightPrimaryContainer,
    onPrimaryContainer = LightOnPrimaryContainer,
    secondaryContainer = LightSecondaryContainer,
    onSecondaryContainer = LightOnSecondaryContainer,
    tertiaryContainer = LightTertiaryContainer,
    onTertiaryContainer = LightOnTertiaryContainer,
)

private val AmoledColors = DarkColors.copy(
    background = Color.Black,
    surface = Color.Black,
    surfaceDim = Color.Black,
    surfaceBright = AmoledSurfaceContainerHighest,
    surfaceVariant = AmoledSurfaceVariant,
    surfaceContainerLowest = AmoledSurfaceContainerLowest,
    surfaceContainerLow = AmoledSurfaceContainerLow,
    surfaceContainer = AmoledSurfaceContainer,
    surfaceContainerHigh = AmoledSurfaceContainerHigh,
    surfaceContainerHighest = AmoledSurfaceContainerHighest,
    outline = AmoledOutline,
    outlineVariant = AmoledOutlineVariant,
    primaryContainer = AmoledPrimaryContainer,
    secondaryContainer = AmoledSecondaryContainer,
    tertiaryContainer = AmoledTertiaryContainer,
)

private val CreamColors = lightColorScheme(
    primary = CreamPrimary,
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = CreamPrimaryContainer,
    onPrimaryContainer = CreamOnPrimaryContainer,
    secondary = CreamSecondary,
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = CreamSecondaryContainer,
    onSecondaryContainer = CreamOnSecondaryContainer,
    tertiary = CreamTertiary,
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = CreamTertiaryContainer,
    onTertiaryContainer = CreamOnTertiaryContainer,
    background = CreamBackground,
    onBackground = CreamOnSurface,
    surface = CreamBackground,
    onSurface = CreamOnSurface,
    surfaceVariant = CreamSurfaceVariant,
    onSurfaceVariant = CreamOnSurfaceVariant,
    surfaceDim = CreamSurfaceContainerHigh,
    surfaceBright = CreamSurfaceContainerLowest,
    surfaceContainerLowest = CreamSurfaceContainerLowest,
    surfaceContainerLow = CreamSurfaceContainerLow,
    surfaceContainer = CreamSurfaceContainer,
    surfaceContainerHigh = CreamSurfaceContainerHigh,
    surfaceContainerHighest = CreamSurfaceContainerHighest,
    outline = CreamOutline,
    outlineVariant = CreamOutlineVariant,
    error = Color(0xFFB3261E),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFF9DEDC),
    onErrorContainer = Color(0xFF410E0B),
)

/** The fixed colors of [this] theme (see [shownColorScheme] for what is really used). */
private fun AppTheme.colorScheme(): ColorScheme = when (this) {
    AppTheme.DARK -> DarkColors
    AppTheme.LIGHT -> LightColors
    AppTheme.AMOLED_DARK -> AmoledColors
    AppTheme.CREAM -> CreamColors
}

/** True when the theme has light backgrounds (so system bar icons must be dark). */
val AppTheme.isLight: Boolean get() = this == AppTheme.LIGHT || this == AppTheme.CREAM

/**
 * The chosen theme, whatever the system's dark mode. Dark is the app's look so far: the wallpaper-based dark colors
 * on Android 12+ (indigo before that); AMOLED dark is the same accents on true black. Light and Cream are fixed.
 */
@Composable
fun WandRemoteTheme(
    theme: AppTheme = AppTheme.DARK,
    content: @Composable () -> Unit,
) {
    MaterialTheme(colorScheme = theme.shownColorScheme(), typography = Typography, content = content)
}

/** The colors [this] theme really uses on this phone (the dark themes follow the wallpaper on Android 12+). */
@Composable
fun AppTheme.shownColorScheme(): ColorScheme {
    val dynamicDark = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) dynamicDarkColorScheme(LocalContext.current) else null
    return when (this) {
        AppTheme.DARK -> dynamicDark ?: DarkColors
        AppTheme.AMOLED_DARK -> dynamicDark?.onBlack() ?: AmoledColors
        else -> colorScheme()
    }
}

/** [this] dark scheme with true-black backgrounds and near-black containers (AMOLED). */
private fun ColorScheme.onBlack(): ColorScheme = copy(
    background = Color.Black,
    surface = Color.Black,
    surfaceDim = Color.Black,
    surfaceBright = AmoledSurfaceContainerHighest,
    surfaceVariant = AmoledSurfaceVariant,
    surfaceContainerLowest = AmoledSurfaceContainerLowest,
    surfaceContainerLow = AmoledSurfaceContainerLow,
    surfaceContainer = AmoledSurfaceContainer,
    surfaceContainerHigh = AmoledSurfaceContainerHigh,
    surfaceContainerHighest = AmoledSurfaceContainerHighest,
)

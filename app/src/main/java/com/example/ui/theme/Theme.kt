package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

@Immutable
data class DiagnosticColors(
    val stable: Color,
    val stableContainer: Color,
    val onStableContainer: Color,
    val watch: Color,
    val watchContainer: Color,
    val onWatchContainer: Color,
    val critical: Color,
    val criticalContainer: Color,
    val onCriticalContainer: Color,
    val info: Color,
    val infoContainer: Color,
    val onInfoContainer: Color,
    val cardBorder: Color,
    val subtleDivider: Color,
    val isDark: Boolean,
)

private val DarkDiagnosticColors = DiagnosticColors(
    stable = SignalMint,
    stableContainer = SignalMintContainer,
    onStableContainer = SignalMintOnContainer,
    watch = AmberWatch,
    watchContainer = AmberContainerDark,
    onWatchContainer = AmberOnContainerDark,
    critical = CoralCritical,
    criticalContainer = CoralContainerDark,
    onCriticalContainer = CoralOnContainerDark,
    info = CobaltSky,
    infoContainer = CobaltContainer,
    onInfoContainer = CobaltOnContainer,
    cardBorder = SlateOutline,
    subtleDivider = SlateOutlineVariant,
    isDark = true,
)

private val LightDiagnosticColors = DiagnosticColors(
    stable = TealPrimaryLight,
    stableContainer = TealContainerLight,
    onStableContainer = TealOnContainerLight,
    watch = AmberWatchLight,
    watchContainer = AmberContainerLight,
    onWatchContainer = AmberOnContainerLight,
    critical = CrimsonCriticalLight,
    criticalContainer = CrimsonContainerLight,
    onCriticalContainer = CrimsonOnContainerLight,
    info = BlueSecondaryLight,
    infoContainer = BlueContainerLight,
    onInfoContainer = BlueOnContainerLight,
    cardBorder = LightOutline,
    subtleDivider = LightOutlineVariant,
    isDark = false,
)

val LocalDiagnosticColors = staticCompositionLocalOf { DarkDiagnosticColors }

private val DarkColorScheme = darkColorScheme(
    primary = SignalMint,
    onPrimary = SignalMintDark,
    primaryContainer = SignalMintContainer,
    onPrimaryContainer = SignalMintOnContainer,
    secondary = CobaltSky,
    onSecondary = ObsidianBg,
    secondaryContainer = CobaltContainer,
    onSecondaryContainer = CobaltOnContainer,
    tertiary = AmberWatch,
    onTertiary = ObsidianBg,
    background = ObsidianBg,
    onBackground = DarkTextPrimary,
    surface = SlateSurface,
    onSurface = DarkTextPrimary,
    surfaceVariant = SlateSurfaceHigh,
    onSurfaceVariant = DarkTextSecondary,
    surfaceContainerLowest = ObsidianBg,
    surfaceContainerLow = SlateSurfaceLow,
    surfaceContainer = SlateSurface,
    surfaceContainerHigh = SlateSurfaceHigh,
    surfaceContainerHighest = SlateSurfaceHighest,
    outline = SlateOutline,
    outlineVariant = SlateOutlineVariant,
    error = CoralCritical,
    onError = ObsidianBg,
    errorContainer = CoralContainerDark,
    onErrorContainer = CoralOnContainerDark,
)

private val LightColorScheme = lightColorScheme(
    primary = TealPrimaryLight,
    onPrimary = Color.White,
    primaryContainer = TealContainerLight,
    onPrimaryContainer = TealOnContainerLight,
    secondary = BlueSecondaryLight,
    onSecondary = Color.White,
    secondaryContainer = BlueContainerLight,
    onSecondaryContainer = BlueOnContainerLight,
    tertiary = AmberWatchLight,
    onTertiary = Color.White,
    background = LightBg,
    onBackground = LightTextPrimary,
    surface = LightSurface,
    onSurface = LightTextPrimary,
    surfaceVariant = LightSurfaceHigh,
    onSurfaceVariant = LightTextSecondary,
    surfaceContainerLowest = LightSurface,
    surfaceContainerLow = LightSurfaceLow,
    surfaceContainer = LightSurface,
    surfaceContainerHigh = LightSurfaceHigh,
    surfaceContainerHighest = LightSurfaceHighest,
    outline = LightOutline,
    outlineVariant = LightOutlineVariant,
    error = CrimsonCriticalLight,
    onError = Color.White,
    errorContainer = CrimsonContainerLight,
    onErrorContainer = CrimsonOnContainerLight,
)

val AppShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

enum class ThemePreference {
    SYSTEM,
    DARK,
    LIGHT,
}

@Composable
fun AppGuardTheme(
    themePreference: ThemePreference = ThemePreference.DARK,
    content: @Composable () -> Unit,
) {
    val darkTheme = when (themePreference) {
        ThemePreference.DARK -> true
        ThemePreference.LIGHT -> false
        ThemePreference.SYSTEM -> isSystemInDarkTheme()
    }

    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val diagnosticColors = if (darkTheme) DarkDiagnosticColors else LightDiagnosticColors

    CompositionLocalProvider(LocalDiagnosticColors provides diagnosticColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AppTypography,
            shapes = AppShapes,
            content = content,
        )
    }
}

package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

@Immutable
data class ExtendedColors(
    val active: Color,
    val activeContainer: Color,
    val expiring: Color,
    val expiringContainer: Color,
    val expired: Color,
    val expiredContainer: Color,
    val heroStart: Color,
    val heroEnd: Color,
)

private val LightExtendedColors = ExtendedColors(
    active = StatusActiveLight,
    activeContainer = Teal100,
    expiring = StatusExpiringLight,
    expiringContainer = Amber100,
    expired = StatusExpiredLight,
    expiredContainer = Rose100,
    heroStart = Cobalt900,
    heroEnd = Color(0xFF0E7490),
)

private val DarkExtendedColors = ExtendedColors(
    active = StatusActiveDark,
    activeContainer = Color(0xFF0F3B3A),
    expiring = StatusExpiringDark,
    expiringContainer = Color(0xFF422A06),
    expired = StatusExpiredDark,
    expiredContainer = Color(0xFF45121A),
    heroStart = Color(0xFF13244A),
    heroEnd = Color(0xFF0C3B4E),
)

val LocalExtendedColors = staticCompositionLocalOf { LightExtendedColors }

private val DarkColorScheme = darkColorScheme(
    primary = Sky400,
    onPrimary = Cobalt950,
    primaryContainer = Color(0xFF172F5C),
    onPrimaryContainer = Sky200,
    secondary = Teal400,
    onSecondary = Color(0xFF042F2E),
    secondaryContainer = Color(0xFF12383A),
    onSecondaryContainer = Color(0xFF99F6E4),
    tertiary = Amber400,
    onTertiary = Color(0xFF451A03),
    tertiaryContainer = Color(0xFF3E2808),
    onTertiaryContainer = Color(0xFFFDE68A),
    error = Rose400,
    onError = Color(0xFF450A0A),
    errorContainer = Color(0xFF4B151B),
    onErrorContainer = Color(0xFFFECACA),
    background = DarkBackground,
    onBackground = DarkOnSurface,
    surface = DarkSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = DarkSurfaceContainer,
    onSurfaceVariant = DarkOnSurfaceVariant,
    surfaceContainerLowest = DarkBackground,
    surfaceContainerLow = DarkSurfaceLow,
    surfaceContainer = DarkSurfaceContainer,
    surfaceContainerHigh = DarkSurfaceHigh,
    surfaceContainerHighest = Color(0xFF253452),
    outline = DarkOutline,
    outlineVariant = DarkOutlineVariant,
)

private val LightColorScheme = lightColorScheme(
    primary = Cobalt500,
    onPrimary = Color.White,
    primaryContainer = Cobalt100,
    onPrimaryContainer = Cobalt900,
    secondary = Teal600,
    onSecondary = Color.White,
    secondaryContainer = Teal100,
    onSecondaryContainer = Teal900,
    tertiary = Amber600,
    onTertiary = Color.White,
    tertiaryContainer = Amber100,
    onTertiaryContainer = Amber900,
    error = Rose600,
    onError = Color.White,
    errorContainer = Rose100,
    onErrorContainer = Rose900,
    background = LightBackground,
    onBackground = LightOnSurface,
    surface = LightSurface,
    onSurface = LightOnSurface,
    surfaceVariant = LightSurfaceContainer,
    onSurfaceVariant = LightOnSurfaceVariant,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = LightSurfaceLow,
    surfaceContainer = LightSurfaceContainer,
    surfaceContainerHigh = LightSurfaceHigh,
    surfaceContainerHighest = Color(0xFFD2DCEB),
    outline = LightOutline,
    outlineVariant = LightOutlineVariant,
)

val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun AppShareTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val extendedColors = if (darkTheme) DarkExtendedColors else LightExtendedColors

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                WindowCompat.getInsetsController(window, view).apply {
                    isAppearanceLightStatusBars = !darkTheme
                    isAppearanceLightNavigationBars = !darkTheme
                }
            }
        }
    }

    CompositionLocalProvider(LocalExtendedColors provides extendedColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AppTypography,
            shapes = AppShapes,
            content = content,
        )
    }
}

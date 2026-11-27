package io.github.joshuaklassen.fortykcc.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.joshuaklassen.fortykcc.domain.logic.ProjectionStatus

private val LightColors = lightColorScheme(
    primary = Color(0xFF456812),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFC5F08B),
    onPrimaryContainer = Color(0xFF102000),
    secondary = Color(0xFF006C4C),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFF89F8C7),
    onSecondaryContainer = Color(0xFF002115),
    tertiary = Color(0xFF006B5D),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFF76F8E0),
    onTertiaryContainer = Color(0xFF00201B),
    error = Color(0xFFBA1A1A),
    errorContainer = Color(0xFFFFDAD6),
    onError = Color(0xFFFFFFFF),
    onErrorContainer = Color(0xFF410002),
    background = Color(0xFFF5FFF3),
    onBackground = Color(0xFF00210E),
    surface = Color(0xFFF5FFF3),
    onSurface = Color(0xFF00210E),
    surfaceVariant = Color(0xFFE1E4D5),
    onSurfaceVariant = Color(0xFF44483D),
    outline = Color(0xFF75796C),
    inverseOnSurface = Color(0xFFC2FFD0),
    inverseSurface = Color(0xFF00391C),
    inversePrimary = Color(0xFFAAD472),
    surfaceTint = Color(0xFF456812),
    outlineVariant = Color(0xFFC5C8B9),
    scrim = Color(0xFF000000),
)

// Generated from the same seed as the light scheme. The previous dark scheme used black primaries
// with dark-on-black text, which failed contrast checks.
private val DarkColors = darkColorScheme(
    primary = Color(0xFFAAD472),
    onPrimary = Color(0xFF1D3700),
    primaryContainer = Color(0xFF2F4F00),
    onPrimaryContainer = Color(0xFFC5F08B),
    secondary = Color(0xFF6CDBAC),
    onSecondary = Color(0xFF003826),
    secondaryContainer = Color(0xFF005139),
    onSecondaryContainer = Color(0xFF89F8C7),
    tertiary = Color(0xFF57DBC4),
    onTertiary = Color(0xFF003730),
    tertiaryContainer = Color(0xFF005046),
    onTertiaryContainer = Color(0xFF76F8E0),
    error = Color(0xFFFFB4AB),
    errorContainer = Color(0xFF93000A),
    onError = Color(0xFF690005),
    onErrorContainer = Color(0xFFFFDAD6),
    background = Color(0xFF1A1C16),
    onBackground = Color(0xFFE3E3D9),
    surface = Color(0xFF1A1C16),
    onSurface = Color(0xFFE3E3D9),
    surfaceVariant = Color(0xFF44483D),
    onSurfaceVariant = Color(0xFFC5C8B9),
    outline = Color(0xFF8F9284),
    inverseOnSurface = Color(0xFF1A1C16),
    inverseSurface = Color(0xFFE3E3D9),
    inversePrimary = Color(0xFF456812),
    surfaceTint = Color(0xFFAAD472),
    outlineVariant = Color(0xFF44483D),
    scrim = Color(0xFF000000),
)

/** Colours for win / contested / loss states, with readable foregrounds in both themes. */
@Immutable
data class StatusColors(
    val winning: Color,
    val onWinning: Color,
    val contested: Color,
    val onContested: Color,
    val losing: Color,
    val onLosing: Color,
) {
    fun container(status: ProjectionStatus) = when (status) {
        ProjectionStatus.WINNING -> winning
        ProjectionStatus.CONTESTED -> contested
        ProjectionStatus.LOSING -> losing
    }

    fun content(status: ProjectionStatus) = when (status) {
        ProjectionStatus.WINNING -> onWinning
        ProjectionStatus.CONTESTED -> onContested
        ProjectionStatus.LOSING -> onLosing
    }
}

private val LightStatus = StatusColors(
    winning = Color(0xFFB7F397), onWinning = Color(0xFF0B2000),
    contested = Color(0xFFFFE08A), onContested = Color(0xFF241A00),
    losing = Color(0xFFFFDAD6), onLosing = Color(0xFF410002),
)

private val DarkStatus = StatusColors(
    winning = Color(0xFF1F5100), onWinning = Color(0xFFB7F397),
    contested = Color(0xFF574500), onContested = Color(0xFFFFE08A),
    losing = Color(0xFF93000A), onLosing = Color(0xFFFFDAD6),
)

/** Spacing tokens so padding is consistent across screens. */
@Immutable
data class Spacing(
    val xs: Dp = 4.dp,
    val sm: Dp = 8.dp,
    val md: Dp = 16.dp,
    val lg: Dp = 24.dp,
    val xl: Dp = 32.dp,
)

val LocalStatusColors = staticCompositionLocalOf { LightStatus }
val LocalSpacing = staticCompositionLocalOf { Spacing() }

object FortyKccTheme {
    val status: StatusColors @Composable get() = LocalStatusColors.current
    val spacing: Spacing @Composable get() = LocalSpacing.current
}

@Composable
fun FortyKccTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit,
) {
    val colorScheme: ColorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> DarkColors
        else -> LightColors
    }
    CompositionLocalProvider(
        LocalStatusColors provides if (darkTheme) DarkStatus else LightStatus,
        LocalSpacing provides Spacing(),
    ) {
        MaterialTheme(colorScheme = colorScheme, content = content)
    }
}

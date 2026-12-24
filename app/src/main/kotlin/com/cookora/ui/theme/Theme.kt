package com.cookora.ui.theme

import android.provider.Settings
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.cookora.R
import com.cookora.domain.model.ThemeMode
import com.cookora.domain.model.UserPreferences

object Brand {
    val Forest = Color(0xFF2D6A4F)
    val ForestDeep = Color(0xFF1B4332)
    val Cream = Color(0xFFF8F5EC)
    val Apricot = Color(0xFFFF9F43)
    val Ink = Color(0xFF101714)
    val Sage = Color(0xFF8FC9A8)
    val action = Brush.linearGradient(listOf(Forest, ForestDeep))
}

private val Light = lightColorScheme(
    primary = Brand.Forest,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDDE9DC),
    onPrimaryContainer = Brand.ForestDeep,
    secondary = Color(0xFF9A5300),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFFFE4C6),
    onSecondaryContainer = Color(0xFF4A2800),
    background = Brand.Cream,
    onBackground = Brand.Ink,
    surface = Color.White,
    onSurface = Brand.Ink,
    surfaceVariant = Color(0xFFEDE9DC),
    onSurfaceVariant = Color(0xFF55615A),
    surfaceContainer = Color(0xFFF3EFE3),
    surfaceContainerHigh = Color(0xFFEDE9DC),
    outline = Color(0xFF7D8A82),
    outlineVariant = Color(0xFFDDD8C8),
    error = Color(0xFFB3341F),
)

private val Dark = darkColorScheme(
    primary = Brand.Sage,
    onPrimary = Color(0xFF07281A),
    primaryContainer = Color(0xFF24503C),
    onPrimaryContainer = Color(0xFFD5EEDD),
    secondary = Brand.Apricot,
    onSecondary = Color(0xFF3B1F00),
    secondaryContainer = Color(0xFF553308),
    onSecondaryContainer = Color(0xFFFFDDB8),
    background = Brand.Ink,
    onBackground = Color(0xFFF1EFE6),
    surface = Color(0xFF19231E),
    onSurface = Color(0xFFF1EFE6),
    surfaceVariant = Color(0xFF26332C),
    onSurfaceVariant = Color(0xFFB3C1B8),
    surfaceContainer = Color(0xFF1D2823),
    surfaceContainerHigh = Color(0xFF26332C),
    outline = Color(0xFF7F8F86),
    outlineVariant = Color(0xFF34433B),
    error = Color(0xFFFFB4A3),
)

private val Serif = FontFamily(Font(R.font.source_serif_semibold, FontWeight.SemiBold))
private val Sans = FontFamily(Font(R.font.manrope_medium, FontWeight.Medium), Font(R.font.manrope_bold, FontWeight.Bold))

private fun serif(size: Int, line: Int, spacing: Double = -0.3) =
    TextStyle(fontFamily = Serif, fontWeight = FontWeight.SemiBold, fontSize = size.sp, lineHeight = line.sp, letterSpacing = spacing.sp)

private fun sans(size: Int, line: Int, weight: FontWeight = FontWeight.Medium) =
    TextStyle(fontFamily = Sans, fontWeight = weight, fontSize = size.sp, lineHeight = line.sp)

private val Type = Typography(
    displayLarge = serif(52, 56, -1.0),
    displayMedium = serif(42, 48, -0.8),
    displaySmall = serif(34, 40, -0.6),
    headlineLarge = serif(30, 36, -0.5),
    headlineMedium = serif(26, 32),
    headlineSmall = serif(22, 28),
    titleLarge = serif(20, 26, 0.0),
    titleMedium = sans(16, 22, FontWeight.Bold),
    titleSmall = sans(14, 20, FontWeight.Bold),
    bodyLarge = sans(16, 24),
    bodyMedium = sans(14, 21),
    bodySmall = sans(12, 17),
    labelLarge = sans(15, 20, FontWeight.Bold),
    labelMedium = sans(13, 17, FontWeight.Bold),
    labelSmall = sans(11, 15, FontWeight.Bold),
)

private val CookoraShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(36.dp),
)

@Immutable
data class Motion(val reduced: Boolean = false, val use3d: Boolean = true)

val LocalMotion = staticCompositionLocalOf { Motion() }
val LocalPreferences = staticCompositionLocalOf { UserPreferences() }
val LocalDarkTheme = staticCompositionLocalOf { false }

@Composable
fun CookoraTheme(preferences: UserPreferences, content: @Composable () -> Unit) {
    val dark = when (preferences.theme) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val context = LocalContext.current
    val window = (context as? android.app.Activity)?.window
    val view = LocalView.current
    if (window != null) {
        SideEffect {
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !dark
                isAppearanceLightNavigationBars = !dark
            }
        }
    }
    val systemReduced = Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    val motion = Motion(
        reduced = preferences.reducedMotion || systemReduced,
        use3d = !preferences.liteGraphics && !LocalInspectionMode.current,
    )
    CompositionLocalProvider(LocalMotion provides motion, LocalPreferences provides preferences, LocalDarkTheme provides dark) {
        MaterialTheme(if (dark) Dark else Light, CookoraShapes, Type) {
            // Text lies directly on the page background, without a Surface that would set its color.
            CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onBackground, content = content)
        }
    }
}

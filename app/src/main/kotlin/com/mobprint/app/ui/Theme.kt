package com.mobprint.app.ui

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat

/**
 * Extended iOS-like colors that do not fit into Material's ColorScheme.
 *
 * SF Pro cannot legally be redistributed inside an Android APK, so the type
 * scale and weights mirror SF Pro's metrics while the platform's system
 * sans-serif does the rendering.
 */
data class MobPalette(
    val isDark: Boolean,
    val background: Color,
    val surface: Color,
    val surfaceElevated: Color,
    val secondarySurface: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textTertiary: Color,
    val separator: Color,
    val hairline: Color,
    val accent: Color,
    val accentSoft: Color,
    val success: Color,
    val destructive: Color,
    val warning: Color,
    val switchOff: Color,
    val segmentedTrack: Color,
    val segmentedSelected: Color,
    val glass: Color,
    val cardBorder: Color,
    val shadow: Color,
)

private val LightPalette = MobPalette(
    isDark = false,
    background = Color(0xFFF2F2F7),
    surface = Color(0xFFFFFFFF),
    surfaceElevated = Color(0xFFFFFFFF),
    secondarySurface = Color(0xFFE5E5EA),
    textPrimary = Color(0xFF000000),
    textSecondary = Color(0xFF6C6C70),
    textTertiary = Color(0xFF8E8E93),
    separator = Color(0xFFC6C6C8),
    hairline = Color(0xFFD1D1D6),
    accent = Color(0xFF007AFF),
    accentSoft = Color(0x1A007AFF),
    success = Color(0xFF34C759),
    destructive = Color(0xFFFF3B30),
    warning = Color(0xFFFF9500),
    switchOff = Color(0xFFE9E9EA),
    segmentedTrack = Color(0x1F767680),
    segmentedSelected = Color(0xFFFFFFFF),
    glass = Color(0xE6F9F9FB),
    cardBorder = Color(0x0F000000),
    shadow = Color(0x14000000),
)

private val DarkPalette = MobPalette(
    isDark = true,
    background = Color(0xFF000000),
    surface = Color(0xFF1C1C1E),
    surfaceElevated = Color(0xFF2C2C2E),
    secondarySurface = Color(0xFF2C2C2E),
    textPrimary = Color(0xFFFFFFFF),
    textSecondary = Color(0xFFAEAEB2),
    textTertiary = Color(0xFF8E8E93),
    separator = Color(0xFF38383A),
    hairline = Color(0xFF38383A),
    accent = Color(0xFF0A84FF),
    accentSoft = Color(0x290A84FF),
    success = Color(0xFF30D158),
    destructive = Color(0xFFFF453A),
    warning = Color(0xFFFF9F0A),
    switchOff = Color(0xFF39393D),
    segmentedTrack = Color(0x3D767680),
    segmentedSelected = Color(0xFF636366),
    glass = Color(0xD91C1C1E),
    cardBorder = Color(0x14FFFFFF),
    shadow = Color(0x66000000),
)

val LocalMobPalette = staticCompositionLocalOf { LightPalette }

/** Semantic type scale modelled on iOS text styles. */
object MobType {
    private val family = FontFamily.SansSerif

    val largeTitle = TextStyle(
        fontFamily = family,
        fontWeight = FontWeight.Bold,
        fontSize = 34.sp,
        lineHeight = 41.sp,
        letterSpacing = 0.2.sp,
    )
    val largeTitleSubtitle = TextStyle(
        fontFamily = family,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 20.sp,
    )
    val navTitle = TextStyle(
        fontFamily = family,
        fontWeight = FontWeight.SemiBold,
        fontSize = 17.sp,
        lineHeight = 22.sp,
    )
    val sheetTitle = TextStyle(
        fontFamily = family,
        fontWeight = FontWeight.Bold,
        fontSize = 20.sp,
        lineHeight = 25.sp,
    )
    val sectionHeader = TextStyle(
        fontFamily = family,
        fontWeight = FontWeight.Medium,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        letterSpacing = 0.1.sp,
    )
    val cardTitle = TextStyle(
        fontFamily = family,
        fontWeight = FontWeight.SemiBold,
        fontSize = 17.sp,
        lineHeight = 22.sp,
    )
    val listTitle = TextStyle(
        fontFamily = family,
        fontWeight = FontWeight.Normal,
        fontSize = 17.sp,
        lineHeight = 22.sp,
    )
    val listValue = TextStyle(
        fontFamily = family,
        fontWeight = FontWeight.Normal,
        fontSize = 17.sp,
        lineHeight = 22.sp,
    )
    val body = TextStyle(
        fontFamily = family,
        fontWeight = FontWeight.Normal,
        fontSize = 17.sp,
        lineHeight = 22.sp,
    )
    val callout = TextStyle(
        fontFamily = family,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 21.sp,
    )
    val subheadline = TextStyle(
        fontFamily = family,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 20.sp,
    )
    val footnote = TextStyle(
        fontFamily = family,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 18.sp,
    )
    val footnoteMedium = TextStyle(
        fontFamily = family,
        fontWeight = FontWeight.Medium,
        fontSize = 13.sp,
        lineHeight = 18.sp,
    )
    val caption = TextStyle(
        fontFamily = family,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp,
    )
    val captionMedium = TextStyle(
        fontFamily = family,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
    )
    val button = TextStyle(
        fontFamily = family,
        fontWeight = FontWeight.SemiBold,
        fontSize = 17.sp,
        lineHeight = 22.sp,
        letterSpacing = 0.1.sp,
    )
    val tabLabel = TextStyle(
        fontFamily = family,
        fontWeight = FontWeight.Medium,
        fontSize = 10.sp,
        lineHeight = 12.sp,
    )
    val banner = TextStyle(
        fontFamily = family,
        fontWeight = FontWeight.Medium,
        fontSize = 15.sp,
        lineHeight = 20.sp,
    )
}

private val MobShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

private val MobMaterialTypography = Typography(
    displaySmall = MobType.largeTitle,
    headlineMedium = MobType.cardTitle,
    titleLarge = MobType.cardTitle,
    titleMedium = MobType.cardTitle,
    titleSmall = MobType.footnoteMedium,
    bodyLarge = MobType.body,
    bodyMedium = MobType.subheadline,
    bodySmall = MobType.footnote,
    labelLarge = MobType.button,
    labelMedium = MobType.footnoteMedium,
    labelSmall = MobType.captionMedium,
)

private fun lightScheme(p: MobPalette) = lightColorScheme(
    primary = p.accent,
    onPrimary = Color.White,
    primaryContainer = p.accentSoft,
    onPrimaryContainer = p.accent,
    secondary = p.textSecondary,
    onSecondary = Color.White,
    secondaryContainer = p.secondarySurface,
    onSecondaryContainer = p.textPrimary,
    tertiary = p.accent,
    onTertiary = Color.White,
    background = p.background,
    onBackground = p.textPrimary,
    surface = p.surface,
    onSurface = p.textPrimary,
    surfaceVariant = p.secondarySurface,
    onSurfaceVariant = p.textSecondary,
    outline = p.separator,
    outlineVariant = p.hairline,
    error = p.destructive,
    onError = Color.White,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = p.surface,
    surfaceContainer = p.surface,
    surfaceContainerHigh = p.surface,
    surfaceContainerHighest = p.surface,
)

private fun darkScheme(p: MobPalette) = darkColorScheme(
    primary = p.accent,
    onPrimary = Color.White,
    primaryContainer = p.accentSoft,
    onPrimaryContainer = p.accent,
    secondary = p.textSecondary,
    onSecondary = Color.Black,
    secondaryContainer = p.secondarySurface,
    onSecondaryContainer = p.textPrimary,
    tertiary = p.accent,
    onTertiary = Color.White,
    background = p.background,
    onBackground = p.textPrimary,
    surface = p.surface,
    onSurface = p.textPrimary,
    surfaceVariant = p.secondarySurface,
    onSurfaceVariant = p.textSecondary,
    outline = p.separator,
    outlineVariant = p.hairline,
    error = p.destructive,
    onError = Color.White,
    surfaceContainerLowest = p.surface,
    surfaceContainerLow = p.surface,
    surfaceContainer = p.surface,
    surfaceContainerHigh = p.surfaceElevated,
    surfaceContainerHighest = p.surfaceElevated,
)

@Composable
fun MobPrintTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val palette = if (darkTheme) DarkPalette else LightPalette
    val scheme: ColorScheme = if (darkTheme) darkScheme(palette) else lightScheme(palette)

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                val controller = WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = !darkTheme
                controller.isAppearanceLightNavigationBars = !darkTheme
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    window.isNavigationBarContrastEnforced = false
                }
            }
        }
    }

    CompositionLocalProvider(LocalMobPalette provides palette) {
        MaterialTheme(
            colorScheme = scheme,
            typography = MobMaterialTypography,
            shapes = MobShapes,
            content = content,
        )
    }
}

/** Shorthand for `LocalMobPalette.current`. */
val colors: MobPalette
    @Composable get() = LocalMobPalette.current

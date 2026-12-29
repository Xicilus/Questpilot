package com.xicilus.questmate.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xicilus.questmate.data.ThemeMode

/** Core brand colours shared by both theme modes. */
private var accentNow by mutableStateOf(Color(0xFF7C5CFF))

/** The accent colour chosen in Settings. Compose redraws whatever reads it when it changes. */
val BrandPurple: Color get() = accentNow
val BrandPurpleDeep = Color(0xFF5B3DF5)
val BrandPurpleBright = Color(0xFF9B7BFF)
val BrandViolet: Color get() = androidx.compose.ui.graphics.lerp(accentNow, Color.White, 0.35f)
val BrandPink = Color(0xFFEC4899)
val BrandCyan = Color(0xFF22D3EE)
val BrandBlue = Color(0xFF38BDF8)
val BrandGreen = Color(0xFF34D399)

@Immutable
data class ExtraColors(
    val success: Color = Color.Unspecified,
    val warning: Color = Color.Unspecified,
    val info: Color = Color.Unspecified,
    val pink: Color = Color.Unspecified,
    val cyan: Color = Color.Unspecified,
    val violet: Color = Color.Unspecified,
    val gold: Color = Color.Unspecified,
    val isDark: Boolean = true
)

val LocalExtra = staticCompositionLocalOf { ExtraColors() }

private val DarkColors = darkColorScheme(
    primary = Color(0xFF8E7CFF),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFF2A2350),
    onPrimaryContainer = Color(0xFFE9E2FF),
    secondary = Color(0xFFB9ACFF),
    onSecondary = Color(0xFF1D1745),
    secondaryContainer = Color(0xFF262049),
    onSecondaryContainer = Color(0xFFE9E2FF),
    tertiary = Color(0xFF7DD3FC),
    onTertiary = Color(0xFF082F3F),
    tertiaryContainer = Color(0xFF123243),
    onTertiaryContainer = Color(0xFFD5F4FF),
    background = Color(0xFF15131E),
    onBackground = Color(0xFFE8EAF0),
    surface = Color(0xFF1E1B2A),
    onSurface = Color(0xFFE8EAF0),
    surfaceVariant = Color(0xFF2A2639),
    onSurfaceVariant = Color(0xFFAAA6BC),
    outline = Color(0xFF453F5C),
    outlineVariant = Color(0xFF302C42),
    error = Color(0xFFFB7185),
    onError = Color(0xFF3B0A15),
    errorContainer = Color(0xFF3E1626),
    onErrorContainer = Color(0xFFFFD9DF),
    surfaceContainerLowest = Color(0xFF0A0B0E),
    surfaceContainerLow = Color(0xFF0F1013),
    surfaceContainer = Color(0xFF131519),
    surfaceContainerHigh = Color(0xFF252233),
    surfaceContainerHighest = Color(0xFF2E2A40),
    surfaceTint = Color(0xFF8E7CFF),
    inverseSurface = Color(0xFFF1ECFF),
    inverseOnSurface = Color(0xFF1A1530),
    inversePrimary = Color(0xFF6A48F5),
    scrim = Color(0xFF000000)
)

private val LightColors = lightColorScheme(
    primary = Color(0xFF6C5CE7),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFE9E4FF),
    onPrimaryContainer = Color(0xFF24145E),
    secondary = Color(0xFF7C5CFF),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFF0EBFF),
    onSecondaryContainer = Color(0xFF2C1A66),
    tertiary = Color(0xFF0284C7),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFCFF6FF),
    onTertiaryContainer = Color(0xFF063B4A),
    background = Color(0xFFF5F6F8),
    onBackground = Color(0xFF1B1E26),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF1B1E26),
    surfaceVariant = Color(0xFFEEF0F4),
    onSurfaceVariant = Color(0xFF5D6472),
    outline = Color(0xFFC9CEDA),
    outlineVariant = Color(0xFFE2E5EC),
    error = Color(0xFFDC2626),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFEE2E2),
    onErrorContainer = Color(0xFF450A0A),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF7F8FA),
    surfaceContainer = Color(0xFFF1F2F5),
    surfaceContainerHigh = Color(0xFFEAECEF),
    surfaceContainerHighest = Color(0xFFE2E5EB),
    surfaceTint = Color(0xFF6C5CE7),
    inverseSurface = Color(0xFF2A2440),
    inverseOnSurface = Color(0xFFF4F1FF),
    inversePrimary = Color(0xFFB9A6FF),
    scrim = Color(0xFF000000)
)

private val AppTypography = Typography(
    headlineLarge = TextStyle(
        fontFamily = FontFamily.Default, fontWeight = FontWeight.SemiBold,
        fontSize = 26.sp, lineHeight = 32.sp, letterSpacing = (-0.3).sp
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.Default, fontWeight = FontWeight.SemiBold,
        fontSize = 22.sp, lineHeight = 28.sp, letterSpacing = (-0.2).sp
    ),
    headlineSmall = TextStyle(
        fontFamily = FontFamily.Default, fontWeight = FontWeight.SemiBold,
        fontSize = 19.sp, lineHeight = 25.sp, letterSpacing = (-0.1).sp
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.Default, fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp, lineHeight = 26.sp, letterSpacing = (-0.1).sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.Default, fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp, lineHeight = 22.sp
    ),
    titleSmall = TextStyle(
        fontFamily = FontFamily.Default, fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp, lineHeight = 20.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.Default, fontWeight = FontWeight.Normal,
        fontSize = 15.sp, lineHeight = 22.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.Default, fontWeight = FontWeight.Normal,
        fontSize = 13.5.sp, lineHeight = 20.sp
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.Default, fontWeight = FontWeight.Normal,
        fontSize = 12.sp, lineHeight = 17.sp
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.Default, fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp, lineHeight = 20.sp
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.Default, fontWeight = FontWeight.Medium,
        fontSize = 12.sp, lineHeight = 16.sp
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.Default, fontWeight = FontWeight.Medium,
        fontSize = 11.sp, lineHeight = 15.sp
    )
)

private val AppShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(20.dp)
)

private val DarkExtra = ExtraColors(
    success = Color(0xFF3FB950),
    warning = Color(0xFFD29922),
    info = Color(0xFF58A6FF),
    pink = Color(0xFFF778BA),
    cyan = Color(0xFF39C5CF),
    violet = Color(0xFFA371F7),
    gold = Color(0xFFE3B341),
    isDark = true
)

private val LightExtra = ExtraColors(
    success = Color(0xFF1A7F37),
    warning = Color(0xFFB7791F),
    info = Color(0xFF0969DA),
    pink = Color(0xFFBF3989),
    cyan = Color(0xFF1B7C83),
    violet = Color(0xFF8250DF),
    gold = Color(0xFF9A6700),
    isDark = false
)

@Composable
fun QuestTheme(mode: ThemeMode, accent: String?, content: @Composable () -> Unit) {
    val chosen = accent?.toLongOrNull(16)?.let { Color(0xFF000000 or it) }
    androidx.compose.runtime.SideEffect { accentNow = chosen ?: Color(0xFF7C5CFF) }
    val dark = when (mode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
    }
    val scheme = if (dark) DarkColors else LightColors
    CompositionLocalProvider(LocalExtra provides if (dark) DarkExtra else LightExtra) {
        MaterialTheme(
            colorScheme = if (chosen == null) scheme else scheme.copy(
                primary = if (dark) androidx.compose.ui.graphics.lerp(chosen, Color.White, 0.2f) else chosen,
                surfaceTint = chosen
            ),
            typography = AppTypography,
            shapes = AppShapes,
            content = content
        )
    }
}

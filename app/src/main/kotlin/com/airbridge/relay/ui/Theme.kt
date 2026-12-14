package com.airbridge.relay.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.airbridge.relay.core.AppGraph
import com.airbridge.relay.data.ThemeMode

// 极光背景用的四个色
val AuroraBlue = Color(0xFF4DA3FF)
val AuroraViolet = Color(0xFF8B7CFF)
val AuroraMint = Color(0xFF5CE6B8)
val AuroraPink = Color(0xFFFF8FB1)

// iOS 系统色
val SystemBlue = Color(0xFF0A84FF)
val SystemCyan = Color(0xFF5AC8FA)
val SystemGreen = Color(0xFF34C759)
val SystemOrange = Color(0xFFFF9F0A)
val SystemRed = Color(0xFFFF3B30)

private val LightColors = lightColorScheme(
    primary = SystemBlue,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDCEBFF),
    onPrimaryContainer = Color(0xFF00315C),
    secondary = SystemCyan,
    onSecondary = Color.White,
    tertiary = Color(0xFFBF5AF2),
    background = Color(0xFFF2F5FA),
    onBackground = Color(0xFF10151F),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF10151F),
    surfaceVariant = Color(0xFFE7ECF5),
    onSurfaceVariant = Color(0xFF5B6472),
    outline = Color(0xFFC3CBD8),
    error = SystemRed,
    onError = Color.White
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF64D2FF),
    onPrimary = Color(0xFF00315C),
    primaryContainer = Color(0xFF0A3A66),
    onPrimaryContainer = Color(0xFFDCEBFF),
    secondary = SystemCyan,
    onSecondary = Color(0xFF00315C),
    tertiary = Color(0xFFBF5AF2),
    background = Color(0xFF070A11),
    onBackground = Color(0xFFF2F5FA),
    surface = Color(0xFF161B26),
    onSurface = Color(0xFFF2F5FA),
    surfaceVariant = Color(0xFF232A38),
    onSurfaceVariant = Color(0xFFA3ADBD),
    outline = Color(0xFF3A4354),
    error = Color(0xFFFF453A),
    onError = Color.White
)

private val AppTypography = Typography(
    displaySmall = TextStyle(fontSize = 34.sp, lineHeight = 40.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp),
    headlineMedium = TextStyle(fontSize = 28.sp, lineHeight = 34.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.3).sp),
    headlineSmall = TextStyle(fontSize = 24.sp, lineHeight = 30.sp, fontWeight = FontWeight.SemiBold),
    titleLarge = TextStyle(fontSize = 20.sp, lineHeight = 26.sp, fontWeight = FontWeight.SemiBold),
    titleMedium = TextStyle(fontSize = 17.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold),
    titleSmall = TextStyle(fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium),
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 21.sp),
    bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 17.sp),
    labelLarge = TextStyle(fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold),
    labelMedium = TextStyle(fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium),
    labelSmall = TextStyle(fontSize = 11.sp, lineHeight = 14.sp, fontWeight = FontWeight.Medium)
)

/**
 * 当前生效的深浅色。
 *
 * 组件里不要再直接调用 `isSystemInDarkTheme()`：设置页可以强制浅色 / 深色，
 * 必须统一读这个值，否则只有 MaterialTheme 变了、玻璃组件不跟着变。
 */
val LocalAppDark = staticCompositionLocalOf { false }

@Composable
fun isAppDark(): Boolean = LocalAppDark.current

@Composable
fun AirBridgeTheme(content: @Composable () -> Unit) {
    val revision = AppGraph.settings.revision.collectAsStateWithLifecycle().value
    val mode = remember(revision) { AppGraph.settings.themeMode }
    val dark = when (mode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    CompositionLocalProvider(LocalAppDark provides dark) {
        MaterialTheme(
            colorScheme = if (dark) DarkColors else LightColors,
            typography = AppTypography,
            content = content
        )
    }
}

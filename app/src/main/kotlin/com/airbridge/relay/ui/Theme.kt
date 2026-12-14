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

// 一个强调色（钴蓝），其余颜色只表达运行状态
val SystemBlue = Color(0xFF1456F0)
val SystemGreen = Color(0xFF2FA36B)
val SystemOrange = Color(0xFFE0912F)
val SystemRed = Color(0xFFE5484D)

private val LightColors = lightColorScheme(
    primary = SystemBlue,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE8EEFF),
    onPrimaryContainer = Color(0xFF0A2A7A),
    secondary = Color(0xFF77777D),
    onSecondary = Color.White,
    tertiary = Color(0xFF77777D),
    background = Color(0xFFF4F4F5),
    onBackground = Color(0xFF0A0A0B),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF0A0A0B),
    surfaceVariant = Color(0xFFECECEE),
    onSurfaceVariant = Color(0xFF77777D),
    outline = Color(0xFFC9C9CE),
    outlineVariant = Color(0xFFE4E4E7),
    error = SystemRed,
    onError = Color.White
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF6B9BFF),
    onPrimary = Color(0xFF03194D),
    primaryContainer = Color(0xFF12306E),
    onPrimaryContainer = Color(0xFFDCE7FF),
    secondary = Color(0xFF98989F),
    onSecondary = Color.Black,
    tertiary = Color(0xFF98989F),
    background = Color(0xFF0A0A0B),
    onBackground = Color(0xFFFFFFFF),
    surface = Color(0xFF151517),
    onSurface = Color(0xFFFFFFFF),
    surfaceVariant = Color(0xFF232326),
    onSurfaceVariant = Color(0xFF9A9AA1),
    outline = Color(0xFF3A3A3E),
    outlineVariant = Color(0xFF2A2A2D),
    error = Color(0xFFFF6B70),
    onError = Color(0xFF2A0507)
)

private val AppTypography = Typography(
    displaySmall = TextStyle(fontSize = 34.sp, lineHeight = 38.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.7).sp),
    headlineMedium = TextStyle(fontSize = 30.sp, lineHeight = 34.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.6).sp),
    headlineSmall = TextStyle(fontSize = 24.sp, lineHeight = 28.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.4).sp),
    titleLarge = TextStyle(fontSize = 20.sp, lineHeight = 26.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.2).sp),
    titleMedium = TextStyle(fontSize = 17.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.1).sp),
    titleSmall = TextStyle(fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold),
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 23.sp),
    bodyMedium = TextStyle(fontSize = 15.sp, lineHeight = 21.sp),
    bodySmall = TextStyle(fontSize = 13.sp, lineHeight = 18.sp),
    labelLarge = TextStyle(fontSize = 16.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold),
    labelMedium = TextStyle(fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold),
    labelSmall = TextStyle(fontSize = 11.sp, lineHeight = 14.sp, fontWeight = FontWeight.Medium)
)

/**
 * 当前生效的深浅色。
 *
 * 组件里不要再直接调用 `isSystemInDarkTheme()`：设置页可以强制浅色 / 深色，
 * 必须统一读这个值，否则只有 MaterialTheme 变了、表面色不跟着变。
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

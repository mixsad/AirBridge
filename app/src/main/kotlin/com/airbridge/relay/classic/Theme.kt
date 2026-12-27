package com.airbridge.relay.classic

import com.airbridge.relay.ParticleBlue
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.airbridge.relay.core.AppGraph
import com.airbridge.relay.data.ThemeMode

// 两个界面共用粒子蓝，其他颜色保留各自的状态含义。
val SystemBlue = ParticleBlue.deep
val SystemGreen = Color(0xFF379A6E)
val SystemOrange = Color(0xFFD4923F)
val SystemRed = Color(0xFFD9575C)

private val LightColors = lightColorScheme(
    primary = SystemBlue,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE6EDFA),
    onPrimaryContainer = Color(0xFF16306B),
    secondary = Color(0xFF77777D),
    onSecondary = Color.White,
    tertiary = Color(0xFF77777D),
    background = Color(0xFFF2F3F6),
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
    primary = ParticleBlue.ice,
    onPrimary = Color(0xFF0B2148),
    primaryContainer = Color(0xFF1C2B47),
    onPrimaryContainer = Color(0xFFD8E4FA),
    secondary = Color(0xFF98989F),
    onSecondary = Color.Black,
    tertiary = Color(0xFF98989F),
    background = Color(0xFF09090B),
    onBackground = Color(0xFFFFFFFF),
    surface = Color(0xFF151517),
    onSurface = Color(0xFFFFFFFF),
    surfaceVariant = Color(0xFF232326),
    onSurfaceVariant = Color(0xFF9A9AA1),
    outline = Color(0xFF3A3A3E),
    outlineVariant = Color(0xFF2A2A2D),
    error = Color(0xFFF08D90),
    onError = Color(0xFF2A0608)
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

/** 深浅色切换的当前插值：0 为浅色、1 为深色，切换时在这之间过渡。 */
private val LocalDarkAmount = staticCompositionLocalOf { 0f }

@Composable
fun isAppDark(): Boolean = LocalAppDark.current

@Composable
fun themeAmount(): Float = LocalDarkAmount.current

/** 按当前过渡位置混合浅色（light）与深色（dark）。 */
@Composable
fun themeMix(light: Color, dark: Color): Color = mixColor(light, dark, LocalDarkAmount.current)

@Composable
fun themeMix(light: Float, dark: Float): Float = mixFloat(light, dark, LocalDarkAmount.current)

fun mixColor(light: Color, dark: Color, amount: Float): Color = lerp(light, dark, amount)

fun mixFloat(light: Float, dark: Float, amount: Float): Float = light + (dark - light) * amount

private fun mixScheme(light: ColorScheme, dark: ColorScheme, t: Float): ColorScheme = light.copy(
    primary = lerp(light.primary, dark.primary, t),
    onPrimary = lerp(light.onPrimary, dark.onPrimary, t),
    primaryContainer = lerp(light.primaryContainer, dark.primaryContainer, t),
    onPrimaryContainer = lerp(light.onPrimaryContainer, dark.onPrimaryContainer, t),
    inversePrimary = lerp(light.inversePrimary, dark.inversePrimary, t),
    secondary = lerp(light.secondary, dark.secondary, t),
    onSecondary = lerp(light.onSecondary, dark.onSecondary, t),
    secondaryContainer = lerp(light.secondaryContainer, dark.secondaryContainer, t),
    onSecondaryContainer = lerp(light.onSecondaryContainer, dark.onSecondaryContainer, t),
    tertiary = lerp(light.tertiary, dark.tertiary, t),
    onTertiary = lerp(light.onTertiary, dark.onTertiary, t),
    tertiaryContainer = lerp(light.tertiaryContainer, dark.tertiaryContainer, t),
    onTertiaryContainer = lerp(light.onTertiaryContainer, dark.onTertiaryContainer, t),
    background = lerp(light.background, dark.background, t),
    onBackground = lerp(light.onBackground, dark.onBackground, t),
    surface = lerp(light.surface, dark.surface, t),
    onSurface = lerp(light.onSurface, dark.onSurface, t),
    surfaceVariant = lerp(light.surfaceVariant, dark.surfaceVariant, t),
    onSurfaceVariant = lerp(light.onSurfaceVariant, dark.onSurfaceVariant, t),
    surfaceTint = lerp(light.surfaceTint, dark.surfaceTint, t),
    inverseSurface = lerp(light.inverseSurface, dark.inverseSurface, t),
    inverseOnSurface = lerp(light.inverseOnSurface, dark.inverseOnSurface, t),
    outline = lerp(light.outline, dark.outline, t),
    outlineVariant = lerp(light.outlineVariant, dark.outlineVariant, t),
    error = lerp(light.error, dark.error, t),
    onError = lerp(light.onError, dark.onError, t),
    errorContainer = lerp(light.errorContainer, dark.errorContainer, t),
    onErrorContainer = lerp(light.onErrorContainer, dark.onErrorContainer, t),
    scrim = lerp(light.scrim, dark.scrim, t),
    surfaceBright = lerp(light.surfaceBright, dark.surfaceBright, t),
    surfaceContainer = lerp(light.surfaceContainer, dark.surfaceContainer, t),
    surfaceContainerHigh = lerp(light.surfaceContainerHigh, dark.surfaceContainerHigh, t),
    surfaceContainerHighest = lerp(light.surfaceContainerHighest, dark.surfaceContainerHighest, t),
    surfaceContainerLow = lerp(light.surfaceContainerLow, dark.surfaceContainerLow, t),
    surfaceContainerLowest = lerp(light.surfaceContainerLowest, dark.surfaceContainerLowest, t),
    surfaceDim = lerp(light.surfaceDim, dark.surfaceDim, t)
)

@Composable
fun AirBridgeTheme(content: @Composable () -> Unit) {
    val revision = AppGraph.settings.revision.collectAsStateWithLifecycle().value
    val mode = remember(revision) { AppGraph.settings.themeMode }
    val dark = when (mode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    // 切换深浅色时让表面色与文字色一起柔和过渡，避免整屏瞬间反差晃眼。
    val amount by animateFloatAsState(
        targetValue = if (dark) 1f else 0f,
        animationSpec = tween(durationMillis = 380, easing = FastOutSlowInEasing),
        label = "themeAmount"
    )
    val barsDark = amount > .5f
    com.airbridge.relay.ui.MatchSystemBars(barsDark)
    CompositionLocalProvider(
        LocalAppDark provides barsDark,
        LocalDarkAmount provides amount
    ) {
        MaterialTheme(
            colorScheme = mixScheme(LightColors, DarkColors, amount),
            typography = AppTypography,
            content = content
        )
    }
}

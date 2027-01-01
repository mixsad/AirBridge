package com.airbridge.relay.classic

import com.airbridge.relay.ParticleBlue
import android.os.SystemClock
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/* ---------- 表面色 ---------- */

/** 页面底色：浅灰纸面，深色近黑。 */
@Composable
fun pageColor(): Color = themeMix(Color(0xFFF2F3F6), Color(0xFF09090B))

/** 卡片表面：浅色纯白，深色 #151517。 */
@Composable
fun cardColor(): Color = themeMix(Color(0xFFFFFFFF), Color(0xFF151517))

/** 次级填充：输入框、圆形控件未选中、胶囊底。 */
@Composable
fun fillColor(): Color = themeMix(Color(0xFFECECEE), Color(0xFF232326))

/** 发丝分隔线。 */
@Composable
fun hairlineColor(): Color = themeMix(Color.Black.copy(alpha = 0.07f), Color.White.copy(alpha = 0.08f))

/** 强调色跟随深浅色。 */
@Composable
fun accentColor(): Color = MaterialTheme.colorScheme.primary

/** 次级文字色。 */
@Composable
fun mutedTextColor(): Color = MaterialTheme.colorScheme.onSurfaceVariant

/* ---------- 背景 ---------- */

/**
 * 低帧率氛围相位：配置变更/呼吸类装饰不需要跟随屏幕满帧刷新。
 * 默认 20fps 足够顺滑，静止时不会让 GPU 与主线程一直满负荷工作。
 */
@Composable
internal fun rememberAmbientPhase(periodMillis: Long, fps: Int = 20): State<Float> {
    val phase = remember { mutableFloatStateOf(0f) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle, periodMillis, fps) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            val interval = (1000L / fps.coerceAtLeast(1)).coerceAtLeast(16L)
            while (true) {
                phase.floatValue = (SystemClock.uptimeMillis() % periodMillis).toFloat() / periodMillis
                delay(interval)
            }
        }
    }
    return phase
}

@Composable
fun GlassBackground(modifier: Modifier = Modifier) {
    val amount = themeAmount()
    val phase = rememberAmbientPhase(26_000L, fps = 12)
    Box(
        modifier
            .fillMaxSize()
            .background(pageColor())
    ) {
        // 缓慢流动的柔和氛围光：低饱和的冷灰蓝、暖白和雾青，只做玻璃底色的明暗层次，不出现鲜艳色块
        Canvas(Modifier.fillMaxSize()) {
            val p = FastOutSlowInEasing.transform(phase.value) * 2f * PI.toFloat()
            val w = size.width
            val h = size.height

            val cool = mixColor(Color(0xFFC9D6E6), Color(0xFF22304A), amount)
            val warm = mixColor(Color(0xFFE9E4DC), Color(0xFF2C2B3A), amount)
            val mist = mixColor(Color(0xFFD6E4E3), Color(0xFF1A3540), amount)

            val coolCenter = Offset(w * (0.14f + 0.06f * cos(p)), h * (0.08f + 0.03f * sin(p)))
            val coolRadius = w * 0.95f
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(cool.copy(alpha = mixFloat(0.75f, 0.65f, amount)), Color.Transparent),
                    center = coolCenter,
                    radius = coolRadius
                ),
                radius = coolRadius,
                center = coolCenter
            )

            val warmCenter = Offset(w * (0.86f + 0.05f * sin(p + 1.3f)), h * (0.22f + 0.04f * cos(p)))
            val warmRadius = w * 0.85f
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(warm.copy(alpha = mixFloat(0.65f, 0.55f, amount)), Color.Transparent),
                    center = warmCenter,
                    radius = warmRadius
                ),
                radius = warmRadius,
                center = warmCenter
            )

            val mistCenter = Offset(w * (0.22f + 0.08f * sin(p * 0.7f)), h * (0.64f + 0.05f * cos(p * 0.8f)))
            val mistRadius = w * 0.80f
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(mist.copy(alpha = mixFloat(0.50f, 0.40f, amount)), Color.Transparent),
                    center = mistCenter,
                    radius = mistRadius
                ),
                radius = mistRadius,
                center = mistCenter
            )

            // 顶部一层极淡的白色天光，让玻璃边缘的高光更自然
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = mixFloat(0.40f, 0.035f, amount)),
                        Color.Transparent
                    ),
                    startY = 0f,
                    endY = h * 0.55f
                )
            )
        }
    }
}

@Composable
fun GlassScaffold(
    modifier: Modifier = Modifier,
    bottomBar: @Composable (() -> Unit)? = null,
    content: @Composable (PaddingValues) -> Unit
) {
    Box(modifier.fillMaxSize()) {
        GlassBackground()
        Scaffold(
            containerColor = Color.Transparent,
            contentColor = MaterialTheme.colorScheme.onBackground,
            bottomBar = { bottomBar?.invoke() },
            content = content
        )
    }
}

/* ---------- 容器 ---------- */

/** 分组卡片：白底、20 圆角、发丝描边。 */
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    corner: Dp = 20.dp,
    padding: PaddingValues = PaddingValues(16.dp),
    onClick: (() -> Unit)? = null,
    solid: Boolean = false,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(corner)
    val base = themeMix(Color.White, Color(0xFF1B1B1F))
    // 玻璃边缘：左上和右下是白光高光，中间过渡到透明，完全不带彩色
    val rim = Brush.linearGradient(
        listOf(
            Color.White.copy(alpha = themeMix(0.98f, 0.42f)),
            Color.White.copy(alpha = themeMix(0.45f, 0.10f)),
            Color.White.copy(alpha = themeMix(0.80f, 0.24f))
        )
    )
    Box(
        modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.bounceClick(onClick = onClick) else Modifier)
            .shadow(
                elevation = 16.dp,
                shape = shape,
                clip = false,
                ambientColor = Color.Black.copy(alpha = themeMix(0.05f, 0.32f)),
                spotColor = Color.Black.copy(alpha = themeMix(0.10f, 0.42f))
            )
            .clip(shape)
            .background(
                base.copy(
                    alpha = if (solid) {
                        themeMix(0.98f, 0.97f)
                    } else {
                        themeMix(0.62f, 0.58f)
                    }
                ),
                shape
            )
            // 顶部斜向高光 + 底部折射微光，模拟液体玻璃的厚度
            .background(
                Brush.verticalGradient(
                    0f to Color.White.copy(alpha = if (solid) 0.05f else themeMix(0.58f, 0.16f)),
                    0.46f to Color.Transparent,
                    1f to Color.White.copy(alpha = themeMix(0.10f, 0.03f))
                ),
                shape
            )
            .border(1.dp, rim, shape)
    ) {
        Column(Modifier.padding(padding), content = content)
    }
}

/** 独立一行卡片：列表里用。 */
@Composable
fun GlassTile(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable RowScope.() -> Unit
) {
    val shape = RoundedCornerShape(16.dp)
    val base = themeMix(Color.White, Color(0xFF1B1B1F))
    val rim = Brush.linearGradient(
        listOf(
            Color.White.copy(alpha = themeMix(0.96f, 0.38f)),
            Color.White.copy(alpha = themeMix(0.42f, 0.08f)),
            Color.White.copy(alpha = themeMix(0.78f, 0.22f))
        )
    )
    Row(
        modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.bounceClick(onClick = onClick) else Modifier)
            .shadow(
                elevation = 10.dp,
                shape = shape,
                clip = false,
                ambientColor = Color.Black.copy(alpha = themeMix(0.04f, 0.30f)),
                spotColor = Color.Black.copy(alpha = themeMix(0.08f, 0.38f))
            )
            .clip(shape)
            .background(base.copy(alpha = themeMix(0.64f, 0.60f)), shape)
            .background(
                Brush.verticalGradient(
                    0f to Color.White.copy(alpha = themeMix(0.52f, 0.14f)),
                    0.44f to Color.Transparent,
                    1f to Color.White.copy(alpha = themeMix(0.10f, 0.03f))
                ),
                shape
            )
            .border(1.dp, rim, shape)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content
    )
}

/** 卡片内的行：无底色，按下浮出一层浅灰。 */
@Composable
fun SurfaceRow(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable RowScope.() -> Unit
) {
    Row(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .then(if (onClick != null) Modifier.rowPress(onClick = onClick) else Modifier)
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content
    )
}

/** 分隔线，可左侧缩进，让线从文字起点开始而不是贴着卡片边。 */
@Composable
fun Hairline(modifier: Modifier = Modifier, start: Dp = 0.dp) {
    Row(modifier.fillMaxWidth()) {
        if (start > 0.dp) Spacer(Modifier.width(start))
        Box(
            Modifier
                .weight(1f)
                .height(0.5.dp)
                .background(hairlineColor())
        )
    }
}

/** 页面大标题，左侧标题、右侧可选操作。 */
@Composable
fun PageHeader(
    title: String,
    trailing: @Composable RowScope.() -> Unit = {}
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(top = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            title,
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.weight(1f)
        )
        trailing()
    }
}

/* ---------- 控件 ---------- */

/** 主按钮纯强调色，次按钮浅灰底 + 强调色文字。 */
@Composable
fun GlassButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    primary: Boolean = true,
    danger: Boolean = false,
    icon: ImageVector? = null,
    scaleOnPress: Boolean = true,
    triggerOnPress: Boolean = false
) {
    val accent = accentColor()
    val shape = RoundedCornerShape(15.dp)
    // 不可用时用中性的白/灰玻璃，不再用淡蓝色，避免和「蓝色=已开启/可操作」混淆
    val contentColor = when {
        !enabled -> mutedTextColor()
        danger -> Color.White
        primary -> Color.White
        else -> accent
    }
    // 主按钮保留玻璃渐变与顶部高光，危险操作沿用红色。
    val primaryTop = themeMix(ParticleBlue.royal, ParticleBlue.blue)
    val primaryBottom = themeMix(ParticleBlue.deep, ParticleBlue.indigo)
    val dangerTop = themeMix(Color(0xFFD65F5B), Color(0xFFC95B58))
    val dangerBottom = themeMix(Color(0xFFC24A46), Color(0xFFA8413F))

    Row(
        modifier = modifier
            .height(50.dp)
            .then(
                when {
                    triggerOnPress -> Modifier.pressAction(enabled = enabled, onPress = onClick)
                    scaleOnPress -> Modifier.bounceClick(enabled = enabled, onClick = onClick)
                    else -> Modifier.pressFade(enabled = enabled, onClick = onClick)
                }
            )
            .shadow(
                elevation = if (!enabled) 3.dp else if (primary) 10.dp else 6.dp,
                shape = shape,
                clip = false,
                ambientColor = if (enabled && primary && !danger) accent.copy(alpha = 0.18f) else Color.Black.copy(alpha = themeMix(0.03f, 0.22f)),
                spotColor = if (enabled && primary && !danger) accent.copy(alpha = 0.24f) else Color.Black.copy(alpha = themeMix(0.06f, 0.28f))
            )
            .clip(shape)
            .background(
                when {
                    !enabled -> Brush.verticalGradient(
                        listOf(
                            Color.White.copy(alpha = themeMix(0.62f, 0.10f)),
                            Color.White.copy(alpha = themeMix(0.34f, 0.04f))
                        )
                    )
                    danger -> Brush.verticalGradient(listOf(dangerTop, dangerBottom))
                    primary -> Brush.verticalGradient(listOf(primaryTop, primaryBottom))
                    else -> Brush.verticalGradient(
                        listOf(
                            Color.White.copy(alpha = themeMix(0.80f, 0.16f)),
                            Color.White.copy(alpha = themeMix(0.42f, 0.05f))
                        )
                    )
                }
            )
            .background(
                Brush.verticalGradient(
                    0f to Color.White.copy(alpha = if (enabled && (primary || danger)) 0.28f else 0.18f),
                    0.48f to Color.Transparent,
                    1f to Color.Transparent
                ),
                shape
            )
            .border(
                1.dp,
                Brush.verticalGradient(
                    listOf(
                        Color.White.copy(alpha = if (enabled && (primary || danger)) 0.52f else themeMix(0.92f, 0.20f)),
                        Color.White.copy(alpha = if (enabled && (primary || danger)) 0.16f else themeMix(0.45f, 0.08f))
                    )
                ),
                shape
            )
            .padding(horizontal = 20.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = contentColor, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(7.dp))
        }
        Text(text, style = MaterialTheme.typography.labelLarge, color = contentColor)
    }
}

/** 输入框：上方灰色小标签，下方填色圆角框，聚焦描一圈强调色。 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun GlassTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    hint: String = "",
    singleLine: Boolean = true,
    maxLines: Int = Int.MAX_VALUE,
    secret: Boolean = false,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default
) {
    val accent = accentColor()
    val shape = RoundedCornerShape(12.dp)
    var focused by remember { mutableStateOf(false) }
    val requester = remember { BringIntoViewRequester() }
    val density = LocalDensity.current
    // 键盘高度变化期间先别滚，等 insets 停稳再滚，避免和弹出动画抢着动
    val imeBottom = WindowInsets.ime.getBottom(density)
    LaunchedEffect(focused, imeBottom) {
        if (!focused) return@LaunchedEffect
        delay(70)
        runCatching { requester.bringIntoView() }
    }

    Column(modifier.fillMaxWidth().bringIntoViewRequester(requester)) {
        if (label.isNotEmpty()) Text(
            label,
            style = MaterialTheme.typography.bodySmall,
            color = mutedTextColor(),
            modifier = Modifier.padding(start = 2.dp, bottom = 6.dp)
        )
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = singleLine,
            maxLines = if (singleLine) 1 else maxLines,
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
            cursorBrush = SolidColor(accent),
            visualTransformation = if (secret) PasswordVisualTransformation() else VisualTransformation.None,
            keyboardOptions = keyboardOptions,
            keyboardActions = keyboardActions,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = if (singleLine) 48.dp else 96.dp)
                .clip(shape)
                .background(fillColor().copy(alpha = themeMix(0.55f, 0.80f)), shape)
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color.White.copy(alpha = themeMix(0.45f, 0.06f)),
                            Color.Transparent
                        )
                    ),
                    shape
                )
                .border(
                    if (focused) 1.5.dp else 1.dp,
                    if (focused) accent else themeMix(Color.Black.copy(alpha = 0.06f), Color.White.copy(alpha = 0.12f)),
                    shape
                )
                .onFocusChanged { focused = it.isFocused }
                .padding(horizontal = 14.dp, vertical = 13.dp),
            decorationBox = { inner ->
                Box(contentAlignment = if (singleLine) Alignment.CenterStart else Alignment.TopStart) {
                    if (value.isEmpty() && hint.isNotBlank()) {
                        Text(
                            hint,
                            style = MaterialTheme.typography.bodyMedium,
                            color = mutedTextColor().copy(alpha = 0.75f)
                        )
                    }
                    inner()
                }
            }
        )
    }
}

/** 开关：蓝色是已开启，白色/浅灰是已关闭，全 App 保持同一套颜色语义。 */
@Composable
fun GlassSwitch(checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    val accent = accentColor()
    val haptics = LocalHapticFeedback.current
    val bg by animateColorAsState(
        targetValue = if (checked) accent else themeMix(Color(0xFFE9EAEE), Color(0xFF2C2D32)),
        animationSpec = tween(110),
        label = "switchTrack"
    )
    val thumb by animateColorAsState(
        targetValue = if (checked) Color.White else themeMix(Color.White, Color(0xFFD8DAE0)),
        animationSpec = tween(110),
        label = "switchThumb"
    )
    Switch(
        checked = checked,
        onCheckedChange = {
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onCheckedChange(it)
        },
        colors = SwitchDefaults.colors(
            checkedThumbColor = thumb,
            checkedTrackColor = bg,
            checkedBorderColor = Color.Transparent,
            uncheckedThumbColor = thumb,
            uncheckedTrackColor = bg,
            uncheckedBorderColor = Color.Transparent
        )
    )
}

/**
 * 选择胶囊：选中用墨色反白（像 iOS 筛选胶囊），未选中是浅灰底灰字。
 * 强调色只留给按钮、链接和运行状态。
 */
@Composable
fun GlassChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    icon: ImageVector? = null
) {
    val shape = CircleShape
    val ink = MaterialTheme.colorScheme.onSurface
    val paper = pageColor()
    val fill by animateColorAsState(
        targetValue = if (selected) ink else fillColor(),
        animationSpec = tween(110),
        label = "chipFill"
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected) paper else mutedTextColor(),
        animationSpec = tween(110),
        label = "chipText"
    )

    Row(
        modifier = Modifier
            .bounceClick(onClick = onClick)
            .clip(shape)
            .background(fill)
            .padding(horizontal = 16.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = contentColor, modifier = Modifier.size(17.dp))
            Spacer(Modifier.width(6.dp))
        }
        Text(
            text,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = contentColor
        )
    }
}

/** 会呼吸的状态点。只有 pulsing 时才创建动画，列表中大量静态圆点不会空转。 */
@Composable
fun StatusDot(color: Color, pulsing: Boolean = false, size: Dp = 8.dp) {
    if (!pulsing) {
        Box(Modifier.size(size).clip(CircleShape).background(color))
        return
    }
    val phase = rememberAmbientPhase(1800L, fps = 24)

    Canvas(Modifier.size(size)) {
        val radius = this.size.minDimension / 2f
        val p = FastOutSlowInEasing.transform(phase.value)
        // 在绘制阶段读取相位值，按 24fps 重绘，避免无限动画把整屏拖到满帧
        drawCircle(
            color = color.copy(alpha = .4f * (1f - p)),
            radius = radius * (1f + p),
            center = center
        )
        drawCircle(color = color, radius = radius, center = center)
    }
}

/* ---------- 动效 ---------- */

/** 按下时快速回弹，去掉系统默认的涟漪；松手收得干脆，不拖尾。 */
@Composable
fun Modifier.bounceClick(enabled: Boolean = true, onClick: () -> Unit): Modifier {
    val interaction = remember { MutableInteractionSource() }
    val haptics = LocalHapticFeedback.current
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.955f else 1f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 780f),
        label = "press"
    )
    val alpha by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.88f else 1f,
        animationSpec = tween(70),
        label = "pressAlpha"
    )
    return this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
            this.alpha = alpha
        }
        .clickable(
            interactionSource = interaction,
            indication = null,
            enabled = enabled,
            onClick = {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            }
        )
}

/** 列表行按下浮出一层浅灰并轻微下沉，松开回弹。 */
@Composable
fun Modifier.rowPress(enabled: Boolean = true, onClick: () -> Unit): Modifier {
    val interaction = remember { MutableInteractionSource() }
    val haptics = LocalHapticFeedback.current
    val pressed by interaction.collectIsPressedAsState()
    val bg by animateColorAsState(
        targetValue = if (pressed && enabled) fillColor() else Color.Transparent,
        animationSpec = tween(90),
        label = "rowPress"
    )
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.992f else 1f,
        animationSpec = spring(dampingRatio = 0.8f, stiffness = 700f),
        label = "rowPressScale"
    )
    return this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .background(bg, RoundedCornerShape(12.dp))
        .clickable(
            interactionSource = interaction,
            indication = null,
            enabled = enabled,
            onClick = {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            }
        )
}

/** 按下变淡并轻微收缩，不改变点击区域。 */
@Composable
fun Modifier.pressFade(enabled: Boolean = true, onClick: () -> Unit): Modifier {
    val interaction = remember { MutableInteractionSource() }
    val haptics = LocalHapticFeedback.current
    val pressed by interaction.collectIsPressedAsState()
    val alpha by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.6f else 1f,
        animationSpec = tween(80),
        label = "pressFade"
    )
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.96f else 1f,
        animationSpec = spring(dampingRatio = 0.76f, stiffness = 720f),
        label = "pressFadeScale"
    )
    return this
        .graphicsLayer {
            this.alpha = alpha
            scaleX = scale
            scaleY = scale
        }
        .clickable(
            interactionSource = interaction,
            indication = null,
            enabled = enabled,
            onClick = {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            }
        )
}

/**
 * 手指按下的瞬间就触发，而不是等抬起。
 * 向导的底部按钮用它：一次物理触摸只会有一次"按下"，所以不管系统多送来几个抬起事件，
 * 都只会前进一步。
 */
@Composable
fun Modifier.pressAction(enabled: Boolean = true, onPress: () -> Unit): Modifier {
    var pressed by remember { mutableStateOf(false) }
    val haptics = LocalHapticFeedback.current
    val alpha by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.68f else 1f,
        animationSpec = tween(80),
        label = "pressAction"
    )
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.97f else 1f,
        animationSpec = spring(dampingRatio = 0.76f, stiffness = 720f),
        label = "pressActionScale"
    )
    return this
        .graphicsLayer {
            this.alpha = alpha
            scaleX = scale
            scaleY = scale
        }
        .pointerInput(enabled, haptics) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false)
                if (!enabled) return@awaitEachGesture
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                pressed = true
                onPress()
                // 之后只等抬手，用来恢复按压反馈
                do {
                    val event = awaitPointerEvent()
                } while (event.changes.any { it.pressed })
                pressed = false
            }
        }
}

/* ---------- 弹层 ---------- */

/** 底部弹层的统一表面色。 */
@Composable
fun sheetColor(): Color = cardColor()

val SheetShape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InfoSheet(title: String, body: String, onDismiss: () -> Unit) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = sheetColor(),
        shape = SheetShape,
        dragHandle = { BottomSheetDefaults.DragHandle() }
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .padding(bottom = 36.dp)
        ) {
            Text(
                title,
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.revealOnEnter(0)
            )
            Spacer(Modifier.height(10.dp))
            Text(
                body,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.revealOnEnter(1)
            )
        }
    }
}

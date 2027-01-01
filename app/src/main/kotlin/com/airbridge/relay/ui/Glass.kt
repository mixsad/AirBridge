package com.airbridge.relay.ui

import com.airbridge.relay.ParticleBlue
import android.os.SystemClock
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay

@Composable fun pageColor(): Color = MaterialTheme.colorScheme.background
@Composable fun cardColor(): Color = MaterialTheme.colorScheme.surface
@Composable fun fillColor(): Color = MaterialTheme.colorScheme.surfaceVariant
@Composable fun hairlineColor(): Color = MaterialTheme.colorScheme.outlineVariant
@Composable fun accentColor(): Color = MaterialTheme.colorScheme.primary
@Composable fun mutedTextColor(): Color = MaterialTheme.colorScheme.onSurfaceVariant
@Composable fun actionColor(): Color = themeMix(ParticleBlue.deep, ParticleBlue.royal)

@Composable
fun GlassBackground(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize().background(pageColor()))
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

// 全部页面采用连续排版。只有悬在内容上方的通知和模态弹窗需要不透明底色。
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    corner: Dp = 20.dp,
    padding: PaddingValues = PaddingValues(vertical = 6.dp),
    onClick: (() -> Unit)? = null,
    solid: Boolean = false,
    content: @Composable ColumnScope.() -> Unit
) {
    val inset = if (solid) padding else PaddingValues(
        top = padding.calculateTopPadding().coerceAtMost(6.dp),
        bottom = padding.calculateBottomPadding().coerceAtMost(6.dp)
    )
    Column(
        modifier.fillMaxWidth()
            .then(if (solid) Modifier.clip(RoundedCornerShape(corner)).background(cardColor()) else Modifier)
            .then(if (onClick != null) Modifier.rowPress(onClick = onClick) else Modifier)
            .padding(inset), content = content
    )
}

@Composable
fun GlassTile(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable RowScope.() -> Unit
) = SurfaceRow(modifier, onClick, content)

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

// 用字距和留白区分行，不在列表上画线。
@Composable
fun Hairline(modifier: Modifier = Modifier, start: Dp = 0.dp) {
    Spacer(modifier.height(if (start > 0.dp) 2.dp else 5.dp))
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
    val background by animateColorAsState(
        when {
            !enabled -> fillColor()
            danger -> Color(0xFFC83246)
            primary -> actionColor()
            else -> fillColor()
        }, tween(220), label = "action"
    )
    val ink = when {
        !enabled -> mutedTextColor()
        primary || danger -> Color.White
        else -> MaterialTheme.colorScheme.onSurface
    }
    Row(
        modifier.heightIn(min = 52.dp)
            .then(when {
                triggerOnPress -> Modifier.pressAction(enabled, onClick)
                scaleOnPress -> Modifier.bounceClick(enabled, onClick)
                else -> Modifier.pressFade(enabled, onClick)
            })
            .clip(CircleShape).background(background)
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        if (icon != null) {
            Icon(icon, null, tint = ink, modifier = Modifier.size(19.dp))
            Spacer(Modifier.width(7.dp))
        }
        Text(text, style = MaterialTheme.typography.labelLarge, color = ink,
            textAlign = TextAlign.Center, fontSize = 15.sp)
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
    val shape = RoundedCornerShape(15.dp)
    var focused by remember { mutableStateOf(false) }
    val requester = remember { BringIntoViewRequester() }
    var field by remember { mutableStateOf(IntSize.Zero) }
    val density = LocalDensity.current
    // 键盘高度变化期间先别滚，等 insets 停稳再滚，避免和弹出动画抢着动
    val imeBottom = WindowInsets.ime.getBottom(density)
    LaunchedEffect(focused, imeBottom, field) {
        if (!focused) return@LaunchedEffect
        delay(70)
        val space = with(density) { 32.dp.toPx() }
        val rect = Rect(0f, 0f, field.width.toFloat(), field.height + space)
        requester.bringIntoView(rect)
    }

    Column(modifier.fillMaxWidth().onSizeChanged { field = it }.bringIntoViewRequester(requester)) {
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
            keyboardOptions = if (secret && keyboardOptions == KeyboardOptions.Default) KeyboardOptions(
                keyboardType = androidx.compose.ui.text.input.KeyboardType.Password, autoCorrectEnabled = false
            ) else keyboardOptions,
            keyboardActions = keyboardActions,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = if (singleLine) 48.dp else 64.dp)
                .clip(shape)
                .background(fillColor(), shape)
                .border(1.25.dp, if (focused) accent else Color.Transparent, shape)
                .onFocusChanged { focused = it.isFocused }
                .padding(horizontal = 14.dp, vertical = 13.dp),
            decorationBox = { inner ->
                Box(contentAlignment = if (singleLine) Alignment.CenterStart else Alignment.TopStart) {
                    if (value.isEmpty() && hint.isNotBlank()) {
                        Text(
                            hint,
                            style = MaterialTheme.typography.bodyMedium,
                            color = mutedTextColor()
                        )
                    }
                    inner()
                }
            }
        )
    }
}

/** 48dp 触控区和独立的滑块位置动画。 */
@Composable
fun GlassSwitch(checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    val haptics = LocalHapticFeedback.current
    val bg by animateColorAsState(
        if (checked) actionColor() else themeMix(Color(0xFFC4CDDD), Color(0xFF343B4A)),
        tween(160), label = "track"
    )
    val pos = animateFloatAsState(if (checked) 1f else 0f,
        spring(dampingRatio = 0.85f, stiffness = 720f), label = "thumb")
    Box(Modifier.size(48.dp).toggleable(
        value = checked,
        interactionSource = remember { MutableInteractionSource() },
        indication = null, role = Role.Switch,
        onValueChange = {
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onCheckedChange(it)
        }
    ), contentAlignment = Alignment.CenterEnd) {
        Box(Modifier.size(43.dp, 26.dp).clip(CircleShape).background(bg).padding(3.dp)) {
            Box(Modifier.size(20.dp).graphicsLayer { translationX = pos.value * 17.dp.toPx() }
                .clip(CircleShape).background(Color.White))
        }
    }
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

/** 低帧率呼吸相位：呼吸状态点按 24fps 重绘即可，避免无限动画把整屏一直拉满帧。 */
@Composable
private fun rememberPulsePhase(periodMillis: Long, fps: Int = 24): State<Float> {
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

/** 会呼吸的状态点。只有 pulsing 时才创建动画，列表中大量静态圆点不会空转。 */
@Composable
fun StatusDot(color: Color, pulsing: Boolean = false, size: Dp = 8.dp) {
    if (!pulsing) {
        Box(Modifier.size(size).clip(CircleShape).background(color))
        return
    }
    val phase = rememberPulsePhase(1800L)

    Canvas(Modifier.size(size)) {
        val radius = this.size.minDimension / 2f
        val p = FastOutSlowInEasing.transform(phase.value)
        // 在绘制阶段读取相位值，避免每帧重组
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
        targetValue = if (pressed && enabled) 0.971f else 1f,
        animationSpec = spring(dampingRatio = 0.84f, stiffness = 670f),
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
    val callback by androidx.compose.runtime.rememberUpdatedState(onPress)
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
        .semantics {
            if (enabled) onClick { onPress(); true }
        }
        .pointerInput(enabled, haptics) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false)
                if (!enabled) return@awaitEachGesture
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                pressed = true
                callback()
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

val SheetShape = RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InfoSheet(title: String, body: String, onDismiss: () -> Unit) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        scrimColor = androidx.compose.ui.graphics.Color.Black.copy(alpha = .23f),
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = sheetColor(),
        shape = SheetShape,
        dragHandle = { SheetHandle() }
    ) {
        Column(
            signalSheetModifier()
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

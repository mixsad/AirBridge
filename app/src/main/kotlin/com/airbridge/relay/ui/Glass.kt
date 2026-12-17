package com.airbridge.relay.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/* ---------- 表面色 ---------- */

/** 页面底色：浅灰纸面，深色近黑。 */
@Composable
fun pageColor(): Color = if (isAppDark()) Color(0xFF0A0A0B) else Color(0xFFF4F4F5)

/** 卡片表面：浅色纯白，深色 #151517。 */
@Composable
fun cardColor(): Color = if (isAppDark()) Color(0xFF151517) else Color(0xFFFFFFFF)

/** 次级填充：输入框、圆形控件未选中、胶囊底。 */
@Composable
fun fillColor(): Color = if (isAppDark()) Color(0xFF232326) else Color(0xFFECECEE)

/** 发丝分隔线。 */
@Composable
fun hairlineColor(): Color = if (isAppDark()) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.07f)

/** 强调色：跟随深浅色。 */
@Composable
fun accentColor(): Color = if (isAppDark()) Color(0xFF6B9BFF) else Color(0xFF1456F0)

/** 次级文字色。 */
@Composable
fun mutedTextColor(): Color = MaterialTheme.colorScheme.onSurfaceVariant

/* ---------- 背景 ---------- */

@Composable
fun GlassBackground(modifier: Modifier = Modifier) {
    Box(
        modifier
            .fillMaxSize()
            .background(pageColor())
    )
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
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(corner)
    Box(
        modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.bounceClick(onClick = onClick) else Modifier)
            .clip(shape)
            .background(cardColor())
            .border(0.5.dp, hairlineColor(), shape)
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
    Row(
        modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.bounceClick(onClick = onClick) else Modifier)
            .clip(shape)
            .background(cardColor())
            .border(0.5.dp, hairlineColor(), shape)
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
    icon: ImageVector? = null,
    scaleOnPress: Boolean = true,
    triggerOnPress: Boolean = false
) {
    val accent = accentColor()
    val shape = RoundedCornerShape(14.dp)
    val fill = if (primary) accent else fillColor()
    val contentColor = if (primary) Color.White else accent

    Row(
        modifier = modifier
            .height(50.dp)
            .graphicsLayer { alpha = if (enabled) 1f else 0.4f }
            .then(
                when {
                    triggerOnPress -> Modifier.pressAction(enabled = enabled, onPress = onClick)
                    scaleOnPress -> Modifier.bounceClick(enabled = enabled, onClick = onClick)
                    else -> Modifier.pressFade(enabled = enabled, onClick = onClick)
                }
            )
            .clip(shape)
            .background(fill)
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
@Composable
fun GlassTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    hint: String = "",
    singleLine: Boolean = true,
    secret: Boolean = false,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default
) {
    val accent = accentColor()
    val shape = RoundedCornerShape(12.dp)
    var focused by remember { mutableStateOf(false) }

    Column(modifier.fillMaxWidth()) {
        Text(
            label,
            style = MaterialTheme.typography.bodySmall,
            color = mutedTextColor(),
            modifier = Modifier.padding(start = 2.dp, bottom = 6.dp)
        )
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = singleLine,
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
            cursorBrush = SolidColor(accent),
            visualTransformation = if (secret) PasswordVisualTransformation() else VisualTransformation.None,
            keyboardOptions = keyboardOptions,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = if (singleLine) 48.dp else 96.dp)
                .clip(shape)
                .background(fillColor())
                .border(1.5.dp, if (focused) accent else Color.Transparent, shape)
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

@Composable
fun GlassSwitch(checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    val dark = isAppDark()
    Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        colors = SwitchDefaults.colors(
            checkedThumbColor = Color.White,
            checkedTrackColor = SystemGreen,
            checkedBorderColor = Color.Transparent,
            uncheckedThumbColor = Color.White,
            uncheckedTrackColor = if (dark) Color(0xFF3A3A3E) else Color(0xFFDCDCE0),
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
        animationSpec = tween(180),
        label = "chipFill"
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected) paper else mutedTextColor(),
        animationSpec = tween(180),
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
    val transition = rememberInfiniteTransition(label = "pulse")
    val scaleState = transition.animateFloat(
        1f, 2f,
        infiniteRepeatable(tween(1800, easing = FastOutSlowInEasing), RepeatMode.Restart),
        label = "scale"
    )
    val alphaState = transition.animateFloat(
        0.4f, 0f,
        infiniteRepeatable(tween(1800, easing = FastOutSlowInEasing), RepeatMode.Restart),
        label = "alpha"
    )

    Canvas(Modifier.size(size)) {
        val radius = this.size.minDimension / 2f
        // 在绘制阶段读取动画值，避免每帧重组
        drawCircle(
            color = color.copy(alpha = alphaState.value),
            radius = radius * scaleState.value,
            center = center
        )
        drawCircle(color = color, radius = radius, center = center)
    }
}

/* ---------- 动效 ---------- */

/** 按下时轻微回弹，去掉系统默认的涟漪。 */
@Composable
fun Modifier.bounceClick(enabled: Boolean = true, onClick: () -> Unit): Modifier {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.96f else 1f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMedium),
        label = "press"
    )
    return this
        .graphicsLayer { scaleX = scale; scaleY = scale }
        .clickable(
            interactionSource = interaction,
            indication = null,
            enabled = enabled,
            onClick = onClick
        )
}

/** 列表行按下浮出一层浅灰，不缩放。 */
@Composable
fun Modifier.rowPress(enabled: Boolean = true, onClick: () -> Unit): Modifier {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val bg by animateColorAsState(
        targetValue = if (pressed && enabled) fillColor() else Color.Transparent,
        animationSpec = tween(140),
        label = "rowPress"
    )
    return this
        .background(bg, RoundedCornerShape(12.dp))
        .clickable(
            interactionSource = interaction,
            indication = null,
            enabled = enabled,
            onClick = onClick
        )
}

/** 按下变淡，不改变点击区域。 */
@Composable
fun Modifier.pressFade(enabled: Boolean = true, onClick: () -> Unit): Modifier {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val alpha by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.55f else 1f,
        animationSpec = tween(120),
        label = "pressFade"
    )
    return this
        .graphicsLayer { this.alpha = alpha }
        .clickable(
            interactionSource = interaction,
            indication = null,
            enabled = enabled,
            onClick = onClick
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
    val alpha by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.72f else 1f,
        animationSpec = tween(120),
        label = "pressAction"
    )
    return this
        .graphicsLayer { this.alpha = alpha }
        .pointerInput(enabled) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false)
                if (!enabled) return@awaitEachGesture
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
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = sheetColor(),
        shape = SheetShape,
        dragHandle = { BottomSheetDefaults.DragHandle() }
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .padding(bottom = 36.dp)
        ) {
            Text(title, style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(10.dp))
            Text(
                body,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

package com.airbridge.relay.ui

import android.os.Build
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
import androidx.compose.foundation.isSystemInDarkTheme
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

/* ---------- 背景 ---------- */

/** 液态玻璃的底：缓慢流动的极光色块。Android 12+ 额外做一层高斯模糊。 */
@Composable
fun GlassBackground(modifier: Modifier = Modifier) {
    val dark = isSystemInDarkTheme()
    val transition = rememberInfiniteTransition(label = "aurora")
    val p1 by transition.animateFloat(
        0f, 1f,
        infiniteRepeatable(tween(22000, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "p1"
    )
    val p2 by transition.animateFloat(
        0f, 1f,
        infiniteRepeatable(tween(28000, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "p2"
    )
    val p3 by transition.animateFloat(
        0f, 1f,
        infiniteRepeatable(tween(19000, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "p3"
    )

    val base = if (dark) listOf(Color(0xFF070A11), Color(0xFF111827))
    else listOf(Color(0xFFF5F8FD), Color(0xFFE4EDFA))
    val blobs = if (dark) {
        listOf(
            AuroraBlue.copy(0.42f), AuroraViolet.copy(0.36f),
            AuroraMint.copy(0.26f), AuroraPink.copy(0.26f)
        )
    } else {
        listOf(
            AuroraBlue.copy(0.50f), AuroraViolet.copy(0.38f),
            AuroraMint.copy(0.42f), AuroraPink.copy(0.34f)
        )
    }

    Box(
        modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(base))
    ) {
        val soften = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Modifier.blur(70.dp)
        } else {
            Modifier
        }
        Canvas(Modifier.fillMaxSize().then(soften)) {
            val w = size.width
            val h = size.height

            fun blob(color: Color, cx: Float, cy: Float, radius: Float) {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(color, Color.Transparent),
                        center = Offset(cx, cy),
                        radius = radius
                    ),
                    radius = radius,
                    center = Offset(cx, cy)
                )
            }

            blob(blobs[0], w * (0.15f + 0.25f * p1), h * (0.12f + 0.10f * p2), w * 0.75f)
            blob(blobs[1], w * (0.85f - 0.20f * p2), h * (0.30f + 0.15f * p3), w * 0.70f)
            blob(blobs[2], w * (0.25f + 0.30f * p3), h * (0.85f - 0.12f * p1), w * 0.80f)
            blob(blobs[3], w * (0.80f - 0.25f * p1), h * (0.75f - 0.10f * p3), w * 0.60f)
        }
    }
}

/** 带玻璃背景的脚手架。 */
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

@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    corner: Dp = 28.dp,
    padding: PaddingValues = PaddingValues(20.dp),
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val dark = isSystemInDarkTheme()
    val shape = RoundedCornerShape(corner)
    val fill = if (dark) listOf(Color.White.copy(0.14f), Color.White.copy(0.05f))
    else listOf(Color.White.copy(0.84f), Color.White.copy(0.54f))
    val stroke = if (dark) listOf(Color.White.copy(0.40f), Color.White.copy(0.06f))
    else listOf(Color.White.copy(0.96f), Color.White.copy(0.30f))

    Box(
        modifier
            .fillMaxWidth()
            .shadow(
                elevation = if (dark) 0.dp else 16.dp,
                shape = shape,
                ambientColor = Color.Black.copy(0.10f),
                spotColor = Color.Black.copy(0.16f)
            )
            .clip(shape)
            .background(Brush.verticalGradient(fill))
            .border(1.dp, Brush.verticalGradient(stroke), shape)
            .then(if (onClick != null) Modifier.bounceClick(onClick = onClick) else Modifier)
    ) {
        Column(Modifier.padding(padding), content = content)
    }
}

/** 列表里的小块玻璃。 */
@Composable
fun GlassTile(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable RowScope.() -> Unit
) {
    val dark = isSystemInDarkTheme()
    val shape = RoundedCornerShape(20.dp)
    val fill = if (dark) listOf(Color.White.copy(0.10f), Color.White.copy(0.04f))
    else listOf(Color.White.copy(0.72f), Color.White.copy(0.44f))
    val stroke = if (dark) listOf(Color.White.copy(0.26f), Color.White.copy(0.04f))
    else listOf(Color.White.copy(0.90f), Color.White.copy(0.26f))

    Row(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Brush.verticalGradient(fill))
            .border(1.dp, Brush.verticalGradient(stroke), shape)
            .then(if (onClick != null) Modifier.bounceClick(onClick = onClick) else Modifier)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content
    )
}

/* ---------- 控件 ---------- */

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
    val dark = isSystemInDarkTheme()
    val shape = CircleShape
    val fill = when {
        primary -> Brush.horizontalGradient(listOf(SystemBlue, SystemCyan))
        dark -> Brush.verticalGradient(listOf(Color.White.copy(0.16f), Color.White.copy(0.06f)))
        else -> Brush.verticalGradient(listOf(Color.White.copy(0.88f), Color.White.copy(0.58f)))
    }
    val stroke = when {
        primary -> listOf(Color.White.copy(0.60f), Color.White.copy(0.06f))
        dark -> listOf(Color.White.copy(0.34f), Color.White.copy(0.06f))
        else -> listOf(Color.White.copy(0.96f), Color.White.copy(0.34f))
    }
    val contentColor = when {
        primary -> Color.White
        dark -> Color.White
        else -> Color(0xFF10151F)
    }

    Row(
        modifier = modifier
            .height(52.dp)
            .then(
                if (primary && enabled) {
                    Modifier.shadow(
                        elevation = 14.dp,
                        shape = shape,
                        ambientColor = SystemBlue.copy(0.30f),
                        spotColor = SystemBlue.copy(0.42f)
                    )
                } else {
                    Modifier
                }
            )
            .clip(shape)
            .background(fill)
            .border(1.dp, Brush.verticalGradient(stroke), shape)
            .then(
                when {
                    triggerOnPress -> Modifier.pressAction(enabled = enabled, onPress = onClick)
                    scaleOnPress -> Modifier.bounceClick(enabled = enabled, onClick = onClick)
                    else -> Modifier.pressFade(enabled = enabled, onClick = onClick)
                }
            )
            .padding(horizontal = 22.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = contentColor, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(
            text,
            style = MaterialTheme.typography.labelLarge,
            color = if (enabled) contentColor else contentColor.copy(alpha = 0.45f)
        )
    }
}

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
    val dark = isSystemInDarkTheme()
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        placeholder = if (hint.isBlank()) null else {
            { Text(hint, style = MaterialTheme.typography.bodySmall) }
        },
        singleLine = singleLine,
        shape = RoundedCornerShape(18.dp),
        visualTransformation = if (secret) PasswordVisualTransformation() else VisualTransformation.None,
        keyboardOptions = keyboardOptions,
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = if (dark) Color.White.copy(0.07f) else Color.White.copy(0.60f),
            unfocusedContainerColor = if (dark) Color.White.copy(0.04f) else Color.White.copy(0.42f),
            focusedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.85f),
            unfocusedBorderColor = if (dark) Color.White.copy(0.18f) else Color.Black.copy(0.10f)
        ),
        modifier = modifier.fillMaxWidth()
    )
}

@Composable
fun GlassSwitch(checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    val dark = isSystemInDarkTheme()
    Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        colors = SwitchDefaults.colors(
            checkedThumbColor = Color.White,
            checkedTrackColor = SystemGreen,
            checkedBorderColor = Color.Transparent,
            uncheckedThumbColor = Color.White,
            uncheckedTrackColor = if (dark) Color.White.copy(0.20f) else Color.Black.copy(0.14f),
            uncheckedBorderColor = Color.Transparent
        )
    )
}

@Composable
fun GlassChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    icon: ImageVector? = null
) {
    val dark = isSystemInDarkTheme()
    val shape = CircleShape
    val fill = when {
        selected -> Brush.horizontalGradient(listOf(SystemBlue, SystemCyan))
        dark -> Brush.verticalGradient(listOf(Color.White.copy(0.12f), Color.White.copy(0.05f)))
        else -> Brush.verticalGradient(listOf(Color.White.copy(0.78f), Color.White.copy(0.46f)))
    }
    val stroke = when {
        selected -> Color.White.copy(0.45f)
        dark -> Color.White.copy(0.20f)
        else -> Color.White.copy(0.85f)
    }
    val contentColor = if (selected) Color.White else MaterialTheme.colorScheme.onSurface

    Row(
        modifier = Modifier
            .clip(shape)
            .background(fill)
            .border(1.dp, stroke, shape)
            .bounceClick(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = contentColor, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
        }
        Text(text, style = MaterialTheme.typography.labelMedium, color = contentColor)
    }
}

/** 会呼吸的状态点。 */
@Composable
fun StatusDot(color: Color, pulsing: Boolean = false, size: Dp = 10.dp) {
    val transition = rememberInfiniteTransition(label = "pulse")
    val scale by transition.animateFloat(
        1f, 2.2f,
        infiniteRepeatable(tween(1500, easing = FastOutSlowInEasing), RepeatMode.Restart),
        label = "scale"
    )
    val alpha by transition.animateFloat(
        0.55f, 0f,
        infiniteRepeatable(tween(1500, easing = FastOutSlowInEasing), RepeatMode.Restart),
        label = "alpha"
    )

    Box(contentAlignment = Alignment.Center) {
        if (pulsing) {
            Box(
                Modifier
                    .size(size)
                    .scale(scale)
                    .clip(CircleShape)
                    .background(color.copy(alpha = alpha))
            )
        }
        Box(Modifier.size(size).clip(CircleShape).background(color))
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
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow),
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

/**
 * 按下时整体变淡，**不改变点击区域**。
 * 底部按钮用它：缩放会让手指在按钮边缘时"掉出"按钮，点击被吞掉。
 */
@Composable
fun Modifier.pressFade(enabled: Boolean = true, onClick: () -> Unit): Modifier {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val alpha by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.78f else 1f,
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
 *
 * 向导的底部按钮用它：一次物理触摸只会有一次"按下"，所以不管系统多送来几个抬起事件，
 * 都只会前进一步。
 */
@Composable
fun Modifier.pressAction(enabled: Boolean = true, onPress: () -> Unit): Modifier {
    var pressed by remember { mutableStateOf(false) }
    val alpha by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.78f else 1f,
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

/** 入场上浮 + 淡入，按序号错开。 */
@Composable
fun EnterFade(index: Int = 0, content: @Composable () -> Unit) {
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(index * 70L)
        visible = true
    }
    val alpha by animateFloatAsState(if (visible) 1f else 0f, tween(420), label = "alpha")
    val offset by animateFloatAsState(
        if (visible) 0f else 26f,
        spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessLow),
        label = "offset"
    )
    Box(Modifier.graphicsLayer { this.alpha = alpha; translationY = offset }) { content() }
}

/* ---------- 说明弹层 ---------- */

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InfoSheet(title: String, body: String, onDismiss: () -> Unit) {
    val dark = isSystemInDarkTheme()
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = if (dark) Color(0xFF1B2130).copy(alpha = 0.98f) else Color.White.copy(alpha = 0.98f),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        dragHandle = { BottomSheetDefaults.DragHandle() }
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .padding(bottom = 36.dp)
        ) {
            Text(title, style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(12.dp))
            Text(
                body,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

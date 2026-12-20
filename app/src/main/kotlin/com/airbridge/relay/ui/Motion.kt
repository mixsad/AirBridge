package com.airbridge.relay.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * 弹层、菜单和卡片进入时的统一动效：短促淡入 + 轻微上浮。
 * 时间更短、位移更小，错峰间隔也很短，整体更干脆利落，不拖泥带水。
 */
@Composable
fun Modifier.revealOnEnter(
    index: Int = 0,
    distance: Dp = 10.dp,
    durationMillis: Int = 240
): Modifier {
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }
    val delay = index.coerceIn(0, 6) * 24
    val alpha by animateFloatAsState(
        targetValue = if (shown) 1f else 0f,
        animationSpec = tween(durationMillis = 150, delayMillis = delay, easing = FastOutSlowInEasing),
        label = "revealAlpha"
    )
    val offset by animateDpAsState(
        targetValue = if (shown) 0.dp else distance,
        animationSpec = tween(durationMillis = durationMillis, delayMillis = delay, easing = FastOutSlowInEasing),
        label = "revealOffset"
    )
    val scale by animateFloatAsState(
        targetValue = if (shown) 1f else 0.992f,
        animationSpec = tween(durationMillis = durationMillis, delayMillis = delay, easing = FastOutSlowInEasing),
        label = "revealScale"
    )
    return this.graphicsLayer {
        this.alpha = alpha
        translationY = offset.toPx()
        scaleX = scale
        scaleY = scale
    }
}

/** 弹层 / 菜单里常用的小幅入场，适合列表项和图标行。 */
@Composable
fun Modifier.slideFadeOnEnter(index: Int = 0): Modifier = revealOnEnter(index = index, distance = 8.dp)

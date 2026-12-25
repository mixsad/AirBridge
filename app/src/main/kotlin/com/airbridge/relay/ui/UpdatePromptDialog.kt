package com.airbridge.relay.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.airbridge.relay.update.ReleaseInfo
import com.airbridge.relay.update.UpdatePrompt
import com.airbridge.relay.update.UpdatePromptManager

/** 每日自动更新提醒 + 红标强制更新拦截弹层。 */
@Composable
fun UpdatePromptHost(
    prompt: UpdatePrompt?,
    onOpenUpdate: (ReleaseInfo) -> Unit
) {
    val current = prompt ?: return
    val context = androidx.compose.ui.platform.LocalContext.current
    val haptics = LocalHapticFeedback.current
    val critical = current.critical
    val release = current.release

    fun dismissOrExit() {
        if (critical) {
            exitApp(context)
        } else {
            UpdatePromptManager.dismiss()
        }
    }

    BackHandler(enabled = true) { dismissOrExit() }

    val scrimAlpha = if (critical) 0.58f else 0.30f
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }
    val scrimFade by animateFloatAsState(
        targetValue = if (shown) 1f else 0f,
        animationSpec = tween(140, easing = FastOutSlowInEasing),
        label = "promptScrim"
    )
    val enterSlide by animateFloatAsState(
        targetValue = if (shown) 0f else 30f,
        animationSpec = tween(190, easing = FastOutSlowInEasing),
        label = "promptIn"
    )
    val enterAlpha by animateFloatAsState(
        targetValue = if (shown) 1f else 0f,
        animationSpec = tween(110),
        label = "promptAlpha"
    )
    val enterScale by animateFloatAsState(
        targetValue = if (shown) 1f else 0.96f,
        animationSpec = spring(dampingRatio = 0.82f, stiffness = 950f),
        label = "promptScale"
    )
    var dragOffset by remember { mutableFloatStateOf(0f) }
    val threshold = with(LocalDensity.current) { 72.dp.toPx() }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = scrimAlpha * scrimFade))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    dismissOrExit()
                }
            ),
        contentAlignment = Alignment.BottomCenter
    ) {
        val accent = if (critical) SystemRed else accentColor()
        GlassCard(
            modifier = Modifier
                .padding(start = 18.dp, end = 18.dp, bottom = 26.dp)
                .graphicsLayer {
                    translationY = dragOffset + enterSlide
                    alpha = enterAlpha * (1f + dragOffset / (threshold * 3f)).coerceIn(0.35f, 1f)
                    scaleX = enterScale
                    scaleY = enterScale
                }
                .pointerInput(release.version, critical) {
                    detectVerticalDragGestures(
                        onVerticalDrag = { change, dragAmount ->
                            change.consume()
                            dragOffset = (dragOffset + dragAmount).coerceAtMost(0f)
                        },
                        onDragEnd = {
                            if (dragOffset <= -threshold) {
                                if (critical) exitApp(context) else UpdatePromptManager.dismiss()
                            } else {
                                dragOffset = 0f
                            }
                        },
                        onDragCancel = { dragOffset = 0f }
                    )
                }
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) { /* 吃掉卡片内点击，避免误触背景 */ },
            corner = 28.dp,
            padding = PaddingValues(horizontal = 20.dp, vertical = 20.dp),
            solid = true
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(46.dp)
                        .clip(RoundedCornerShape(15.dp))
                        .background(accent.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        if (critical) Icons.Rounded.ErrorOutline else Icons.Rounded.SystemUpdate,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(23.dp)
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        if (critical) "重要更新" else "发现新版本",
                        style = MaterialTheme.typography.labelMedium,
                        color = accent
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        "AirBridge v${release.version}",
                        style = MaterialTheme.typography.titleLarge
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
            Text(
                if (critical) {
                    "此次更新涉及漏洞修复和安全相关，请更新后再使用软件，未更新将无法继续运行。"
                } else {
                    "新版本 v${release.version} 已发布，建议更新到最新版本。"
                },
                style = MaterialTheme.typography.bodyMedium,
                color = if (critical) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(20.dp))
            GlassButton(
                text = if (critical) "立即更新" else "去更新",
                onClick = { onOpenUpdate(release) },
                modifier = Modifier.fillMaxWidth(),
                icon = Icons.Rounded.SystemUpdate
            )
            Spacer(Modifier.height(10.dp))
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center
            ) {
                Text(
                    if (critical) "关闭提示将退出应用" else "上滑关闭",
                    style = MaterialTheme.typography.labelSmall,
                    color = mutedTextColor(),
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

private fun exitApp(context: Context) {
    runCatching { com.airbridge.relay.service.RelayService.stop(context.applicationContext) }
    val activity = context.findActivity()
    if (activity != null) {
        activity.finishAndRemoveTask()
    } else {
        (context as? Activity)?.finishAffinity()
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

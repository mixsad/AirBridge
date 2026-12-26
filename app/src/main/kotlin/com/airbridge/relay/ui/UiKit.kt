package com.airbridge.relay.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.sin

/** 分组小标题：灰色 13sp，放在卡片上方。 */
@Composable
fun SectionCaption(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.labelMedium,
        color = mutedTextColor(),
        modifier = modifier.padding(start = 4.dp, end = 4.dp)
    )
}

/**
 * 信号信标：AirBridge 的主视觉。
 *
 * 运行中时中心点向外扩散三圈细环，像在持续发出信号；停止时只剩一个静止的点和一圈淡淡的环。
 * 全 App 只在这一处做持续动效，其余地方保持安静。
 */
@Composable
fun SignalBeacon(
    active: Boolean,
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 64.dp
) {
    val phaseState: androidx.compose.runtime.State<Float> = if (active) {
        val transition = rememberInfiniteTransition(label = "beacon")
        transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(2400, easing = LinearEasing), RepeatMode.Restart),
            label = "phase"
        )
    } else {
        remember { androidx.compose.runtime.mutableStateOf(0f) }
    }

    val rings = 3

    Canvas(modifier.size(size)) {
        // 在绘制阶段读取动画值，只触发重绘，不带动整个页面每帧重组
        val phase = phaseState.value
        val center = Offset(this.size.width / 2f, this.size.height / 2f)
        val maxR = this.size.minDimension / 2f
        val dotR = maxR * 0.15f
        if (active) {
            for (i in 0 until rings) {
                val p = (phase + i / rings.toFloat()) % 1f
                val r = maxR * (0.30f + 0.70f * p)
                // 两端透明度都归零，相位回绕时不会突然从中心冒出亮环，循环更连贯
                val envelope = sin(p * PI).toFloat()
                drawCircle(
                    color = tint.copy(alpha = envelope * 0.46f),
                    radius = r,
                    center = center,
                    style = Stroke(width = 1.5.dp.toPx())
                )
            }
            drawCircle(color = tint, radius = dotR, center = center)
        } else {
            drawCircle(
                color = tint.copy(alpha = 0.25f),
                radius = maxR * 0.70f,
                center = center,
                style = Stroke(width = 1.5.dp.toPx())
            )
            drawCircle(color = tint.copy(alpha = 0.5f), radius = dotR, center = center)
        }
    }
}

/** 圆形开关：选中是实心强调色 + 白图标，未选中是浅灰圆 + 灰图标，标签在下方。 */
@Composable
fun RoundToggle(
    icon: ImageVector,
    label: String,
    checked: Boolean,
    onToggle: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = accentColor()
    val dark = isAppDark()
    val bg by animateColorAsState(
        targetValue = if (checked) accent else fillColor(),
        animationSpec = tween(120),
        label = "roundBg"
    )
    val tint by animateColorAsState(
        targetValue = if (checked) Color.White else mutedTextColor(),
        animationSpec = tween(120),
        label = "roundTint"
    )
    val labelColor by animateColorAsState(
        targetValue = if (checked) MaterialTheme.colorScheme.onSurface else mutedTextColor(),
        animationSpec = tween(120),
        label = "roundLabel"
    )

    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier
                .size(58.dp)
                .bounceClick { onToggle(!checked) }
                .then(
                    if (checked) Modifier.shadow(
                        elevation = 10.dp,
                        shape = CircleShape,
                        clip = false,
                        ambientColor = accent.copy(alpha = 0.22f),
                        spotColor = accent.copy(alpha = 0.28f)
                    ) else Modifier
                )
                .clip(CircleShape)
                .background(
                    Brush.verticalGradient(
                        if (checked) {
                            listOf(
                                if (dark) Color(0xFF6D8FD6) else Color(0xFF5F86D8),
                                if (dark) Color(0xFF4566B6) else Color(0xFF3A62BE)
                            )
                        } else {
                            // 关闭：白色玻璃，灰色图标，和「蓝色=已开启」形成明确区分
                            listOf(
                                Color.White.copy(alpha = if (dark) 0.10f else 0.72f),
                                bg.copy(alpha = if (dark) 0.72f else 0.88f)
                            )
                        }
                    )
                )
                .background(
                    Brush.verticalGradient(
                        0f to Color.White.copy(alpha = if (checked) 0.26f else 0.18f),
                        0.5f to Color.Transparent,
                        1f to Color.Transparent
                    )
                )
                .border(
                    1.dp,
                    if (checked) Color.White.copy(alpha = 0.42f) else Color.White.copy(alpha = if (dark) 0.16f else 0.85f),
                    CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                icon,
                contentDescription = label,
                tint = tint,
                modifier = Modifier.size(24.dp)
            )
        }
        Spacer(Modifier.height(8.dp))
        Text(label, style = MaterialTheme.typography.bodySmall, color = labelColor)
    }
}

/** 轻量胶囊按钮：浅灰底 + 墨色图标和文字。 */
@Composable
fun PillButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .height(40.dp)
            .pressFade(onClick = onClick)
            .clip(CircleShape)
            .background(fillColor())
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.size(16.dp)
        )
        Spacer(Modifier.width(6.dp))
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/** 紧凑主按钮：强调色胶囊，用在卡片右侧的行内操作。 */
@Composable
fun SmallButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val accent = accentColor()
    val dark = isAppDark()
    Box(
        modifier
            .height(38.dp)
            .graphicsLayer { alpha = if (enabled) 1f else 0.4f }
            .then(if (enabled) Modifier.bounceClick(onClick = onClick) else Modifier)
            .clip(CircleShape)
            .background(
                Brush.verticalGradient(
                    listOf(
                        if (dark) Color(0xFF6D8FD6) else Color(0xFF5F86D8),
                        if (dark) Color(0xFF4566B6) else Color(0xFF3A62BE)
                    )
                )
            )
            .background(
                Brush.verticalGradient(
                    0f to Color.White.copy(alpha = 0.24f),
                    0.5f to Color.Transparent
                )
            )
            .border(1.dp, Color.White.copy(alpha = 0.34f), CircleShape)
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text,
            style = MaterialTheme.typography.labelMedium,
            color = Color.White,
            maxLines = 1
        )
    }
}

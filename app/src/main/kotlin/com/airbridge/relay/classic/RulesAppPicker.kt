package com.airbridge.relay.classic

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.airbridge.relay.data.Rules
import com.airbridge.relay.ui.AppOption

/** 两张并排的模式卡片：用动作描述代替“黑名单 / 白名单”，一眼知道选中后会怎样。 */
@Composable
fun NotificationModeCards(mode: String, onSelect: (String) -> Unit) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        ModeCard(
            modifier = Modifier.weight(1f),
            icon = Icons.Rounded.CheckCircle,
            title = "只转发选中的",
            body = "选中的 App 才转发",
            selected = mode == Rules.MODE_WHITELIST,
            onClick = { onSelect(Rules.MODE_WHITELIST) }
        )
        ModeCard(
            modifier = Modifier.weight(1f),
            icon = Icons.Rounded.Block,
            title = "只屏蔽选中的",
            body = "选中的 App 不转发",
            selected = mode == Rules.MODE_BLACKLIST,
            onClick = { onSelect(Rules.MODE_BLACKLIST) }
        )
    }
}

@Composable
private fun ModeCard(
    icon: ImageVector,
    title: String,
    body: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = accentColor()
    val shape = RoundedCornerShape(18.dp)
    val bg by animateColorAsState(
        targetValue = if (selected) {
            themeMix(Color(0xFFF1F5FD).copy(alpha = 0.94f), Color(0xFF1E2638).copy(alpha = 0.86f))
        } else {
            themeMix(Color.White.copy(alpha = 0.62f), Color(0xFF1B1B1F).copy(alpha = 0.58f))
        },
        animationSpec = tween(110),
        label = "modeBg"
    )
    val border by animateColorAsState(
        targetValue = if (selected) accent.copy(alpha = 0.6f) else Color.White.copy(alpha = themeMix(0.85f, 0.22f)),
        animationSpec = tween(110),
        label = "modeBorder"
    )
    val iconTint by animateColorAsState(
        targetValue = if (selected) accent else mutedTextColor(),
        animationSpec = tween(110),
        label = "modeIcon"
    )
    val iconBg by animateColorAsState(
        targetValue = if (selected) accent.copy(alpha = themeMix(0.14f, 0.28f)) else fillColor(),
        animationSpec = tween(110),
        label = "modeIconBg"
    )
    val selectScale by animateFloatAsState(
        targetValue = if (selected) 1f else 0.975f,
        animationSpec = spring(dampingRatio = 0.82f, stiffness = 900f),
        label = "modeScale"
    )
    Column(
        modifier
            .graphicsLayer {
                scaleX = selectScale
                scaleY = selectScale
            }
            .bounceClick(onClick = onClick)
            .clip(shape)
            .background(bg)
            .background(
                Brush.verticalGradient(
                    0f to Color.White.copy(alpha = themeMix(0.42f, 0.10f)),
                    0.46f to Color.Transparent,
                    1f to Color.White.copy(alpha = themeMix(0.08f, 0.02f))
                ),
                shape
            )
            .border(if (selected) 1.4.dp else 1.dp, border, shape)
            .padding(horizontal = 14.dp, vertical = 13.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(iconBg),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(18.dp)
                )
            }
            Spacer(Modifier.weight(1f))
            Box(
                Modifier
                    .size(19.dp)
                    .clip(CircleShape)
                    .background(if (selected) accent else Color.Transparent)
                    .border(
                        1.4.dp,
                        if (selected) Color.Transparent else themeMix(Color.Black.copy(alpha = 0.16f), Color.White.copy(alpha = 0.26f)),
                        CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                if (selected) {
                    Icon(
                        Icons.Rounded.Check,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(12.dp)
                    )
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 1)
        Spacer(Modifier.height(2.dp))
        Text(
            body,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
    }
}

/** 四列 App 图标网格：选中项描蓝圈并浮出对勾徽章。 */
@Composable
fun InstalledAppGrid(
    apps: List<AppOption>,
    selected: Set<String>,
    onToggle: (String, Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        apps.chunked(4).forEach { row ->
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                row.forEach { app ->
                    val isSelected = app.pkg in selected
                    AppIconTile(
                        app = app,
                        selected = isSelected,
                        onClick = { onToggle(app.pkg, !isSelected) },
                        modifier = Modifier.weight(1f).semantics { toggleableState = ToggleableState(isSelected) }
                    )
                }
                repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun AppIconTile(
    app: AppOption,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = accentColor()
    val shape = RoundedCornerShape(18.dp)
    val ring by animateColorAsState(
        targetValue = if (selected) accent else Color.Transparent,
        animationSpec = tween(100),
        label = "appRing"
    )
    val tileBg by animateColorAsState(
        targetValue = if (selected) accent.copy(alpha = themeMix(0.10f, 0.16f)) else Color.Transparent,
        animationSpec = tween(100),
        label = "appTileBg"
    )
    val labelColor by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.onSurface else mutedTextColor(),
        animationSpec = tween(100),
        label = "appLabel"
    )
    val iconScale by animateFloatAsState(
        targetValue = if (selected) 1f else 0.95f,
        animationSpec = spring(dampingRatio = 0.8f, stiffness = 900f),
        label = "appScale"
    )
    val badgeScale by animateFloatAsState(
        targetValue = if (selected) 1f else 0.3f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 900f),
        label = "appBadge"
    )
    Column(
        modifier
            .bounceClick(onClick = onClick)
            .clip(shape)
            .background(tileBg, shape)
            .padding(vertical = 8.dp, horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(Modifier.size(58.dp)) {
            Box(
                Modifier
                    .size(56.dp)
                    .align(Alignment.Center)
                    .graphicsLayer {
                        scaleX = iconScale
                        scaleY = iconScale
                    }
                    .clip(RoundedCornerShape(16.dp))
                    .border(if (selected) 2.dp else 0.dp, ring, RoundedCornerShape(16.dp)),
                contentAlignment = Alignment.Center
            ) {
                if (app.icon != null) {
                    Image(
                        bitmap = app.icon,
                        contentDescription = null,
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(12.dp)),
                        contentScale = ContentScale.Fit
                    )
                } else {
                    Box(
                        Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(fillColor()),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Rounded.Android,
                            contentDescription = null,
                            tint = mutedTextColor(),
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
            }
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .size(19.dp)
                    .graphicsLayer {
                        scaleX = badgeScale
                        scaleY = badgeScale
                        alpha = if (selected) 1f else 0f
                    }
                    .clip(CircleShape)
                    .background(accent)
                    .border(1.6.dp, themeMix(Color.White, Color(0xFF151517)), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Rounded.Check,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(12.dp)
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            app.label,
            localize = false,
            style = MaterialTheme.typography.labelSmall,
            color = labelColor,
            fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

package com.airbridge.relay.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PhoneForwarded
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.airbridge.relay.core.AppGraph
import com.airbridge.relay.data.CallDetailOptions
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 来电通知内容自定义弹层：勾选要显示的字段，顶部实时预览通知效果。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CallDetailOptionsSheet(revision: Long, onDismiss: () -> Unit) {
    val options = remember(revision) { AppGraph.settings.callDetailOptions }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val sampleTime = remember { SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date()) }

    fun update(block: (CallDetailOptions) -> CallDetailOptions) {
        AppGraph.settings.updateCallDetailOptions(block)
    }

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
                .padding(bottom = 30.dp)
        ) {
            Row(
                Modifier.revealOnEnter(0),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(accentColor().copy(alpha = 0.12f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Rounded.Call,
                        contentDescription = null,
                        tint = accentColor(),
                        modifier = Modifier.size(22.dp)
                    )
                }
                Spacer(Modifier.width(13.dp))
                Column(Modifier.weight(1f)) {
                    Text("来电通知内容", style = MaterialTheme.typography.titleLarge)
                    Spacer(Modifier.height(2.dp))
                    Text(
                        "号码始终显示，其余细节由你决定",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(Modifier.height(18.dp))
            Text(
                "通知预览",
                style = MaterialTheme.typography.labelMedium,
                color = mutedTextColor(),
                modifier = Modifier.revealOnEnter(1)
            )
            Spacer(Modifier.height(8.dp))
            CallNotificationPreview(
                options = options,
                sampleTime = sampleTime,
                modifier = Modifier.revealOnEnter(2)
            )

            Spacer(Modifier.height(22.dp))
            Text(
                "显示哪些内容",
                style = MaterialTheme.typography.labelMedium,
                color = mutedTextColor(),
                modifier = Modifier.revealOnEnter(3)
            )
            Spacer(Modifier.height(8.dp))
            GlassCard(padding = PaddingValues(horizontal = 16.dp, vertical = 4.dp)) {
                OptionRow(
                    index = 4,
                    icon = Icons.Rounded.LocationOn,
                    title = "归属地",
                    subtitle = "显示省、市和运营商",
                    checked = options.showArea,
                    onChange = { value -> update { it.copy(showArea = value) } }
                )
                Hairline(start = 30.dp)
                OptionRow(
                    index = 5,
                    icon = Icons.Rounded.Schedule,
                    title = "来电时间",
                    subtitle = "显示具体的日期和时间",
                    checked = options.showTime,
                    onChange = { value -> update { it.copy(showTime = value) } }
                )
                Hairline(start = 30.dp)
                OptionRow(
                    index = 6,
                    icon = Icons.Rounded.Timer,
                    title = "响铃时长",
                    subtitle = "未接来电显示响了多久",
                    checked = options.showRingDuration,
                    onChange = { value -> update { it.copy(showRingDuration = value) } }
                )
                Hairline(start = 30.dp)
                OptionRow(
                    index = 7,
                    icon = Icons.Rounded.Person,
                    title = "联系人",
                    subtitle = "通话记录里有姓名时显示",
                    checked = options.showContact,
                    onChange = { value -> update { it.copy(showContact = value) } }
                )
                Hairline(start = 30.dp)
                OptionRow(
                    index = 8,
                    icon = Icons.Rounded.Call,
                    title = "被呼号码",
                    subtitle = "转接场景下的实际被叫号码",
                    checked = options.showViaNumber,
                    onChange = { value -> update { it.copy(showViaNumber = value) } }
                )
                Hairline(start = 30.dp)
                OptionRow(
                    index = 9,
                    icon = Icons.Rounded.PhoneForwarded,
                    title = "呼叫转移",
                    subtitle = "系统标记为呼叫转移时显示",
                    checked = options.showForwarded,
                    onChange = { value -> update { it.copy(showForwarded = value) } }
                )
            }

            Spacer(Modifier.height(16.dp))
            Text(
                "修改后立即生效，只影响之后的新来电通知。",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.revealOnEnter(10)
            )
            Spacer(Modifier.height(12.dp))
            GlassButton(
                text = "恢复默认",
                onClick = { update { CallDetailOptions() } },
                modifier = Modifier
                    .fillMaxWidth()
                    .revealOnEnter(11),
                primary = false,
                icon = Icons.Rounded.Refresh
            )
        }
    }
}

@Composable
private fun OptionRow(
    index: Int,
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .revealOnEnter(index)
            .padding(vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = if (checked) accentColor() else mutedTextColor(),
            modifier = Modifier.size(18.dp)
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Spacer(Modifier.height(1.dp))
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.width(10.dp))
        GlassSwitch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun CallNotificationPreview(
    options: CallDetailOptions,
    sampleTime: String,
    modifier: Modifier = Modifier
) {
    val dark = isAppDark()
    val shape = RoundedCornerShape(20.dp)
    Column(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .background(fillColor().copy(alpha = if (dark) 0.72f else 0.55f), shape)
            .background(
                androidx.compose.ui.graphics.Brush.verticalGradient(
                    listOf(
                        Color.White.copy(alpha = if (dark) 0.08f else 0.55f),
                        Color.Transparent
                    )
                ),
                shape
            )
            .border(1.dp, Color.White.copy(alpha = if (dark) 0.12f else 0.85f), shape)
            .padding(horizontal = 16.dp, vertical = 14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(SystemRed.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Rounded.CallEnd,
                    contentDescription = null,
                    tint = SystemRed,
                    modifier = Modifier.size(17.dp)
                )
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text("未接来电", style = MaterialTheme.typography.titleSmall)
                Text(
                    "AirBridge · 现在",
                    style = MaterialTheme.typography.labelSmall,
                    color = mutedTextColor()
                )
            }
            Text(
                "预览",
                style = MaterialTheme.typography.labelSmall,
                color = accentColor(),
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(accentColor().copy(alpha = 0.12f))
                    .padding(horizontal = 9.dp, vertical = 4.dp)
            )
        }
        Spacer(Modifier.height(12.dp))
        Text(
            formatDisplayNumber("13800138000"),
            style = MaterialTheme.typography.titleMedium.copy(letterSpacing = 0.6.sp)
        )
        PreviewLine(visible = options.showArea) { Text("北京 · 移动", style = MaterialTheme.typography.bodySmall, color = mutedTextColor()) }
        PreviewLine(visible = options.showRingDuration) { Text("响了 12 秒，没接到", style = MaterialTheme.typography.bodySmall, color = mutedTextColor()) }
        PreviewLine(visible = options.showTime) { Text("来电时间：$sampleTime", style = MaterialTheme.typography.bodySmall, color = mutedTextColor()) }
        PreviewLine(visible = options.showContact) { Text("联系人：张三", style = MaterialTheme.typography.bodySmall, color = mutedTextColor()) }
        PreviewLine(visible = options.showViaNumber) { Text("被呼号码：13800138000", style = MaterialTheme.typography.bodySmall, color = mutedTextColor()) }
        PreviewLine(visible = options.showForwarded) { Text("呼叫转移：是", style = MaterialTheme.typography.bodySmall, color = mutedTextColor()) }
    }
}

@Composable
private fun PreviewLine(visible: Boolean, content: @Composable () -> Unit) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(120)) + expandVertically(tween(160)),
        exit = fadeOut(tween(90)) + shrinkVertically(tween(130))
    ) {
        Box(Modifier.padding(top = 4.dp)) { content() }
    }
}

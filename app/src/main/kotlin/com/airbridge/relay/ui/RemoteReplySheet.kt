package com.airbridge.relay.ui

import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Reply
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.airbridge.relay.core.AppGraph
import com.airbridge.relay.reply.ReplyControl

/** 远程回复开关与说明弹层：接收端直接回复已转发的短信或应用通知。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun RemoteReplySheet(revision: Long, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val enabled = remember(revision) { AppGraph.settings.remoteReplyEnabled }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    fun change(value: Boolean) {
        AppGraph.settings.setRemoteReplyEnabled(value)
        if (value) ReplyControl.apply(context) else ReplyControl.stop()
    }

    ModalBottomSheet(
        scrimColor = androidx.compose.ui.graphics.Color.Black.copy(alpha = .23f),
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = sheetColor(),
        shape = SheetShape,
        dragHandle = { SheetHandle() }
    ) {
        SettingsSheetBody(
            title = "远程回复",
            subtitle = "让主力机直接回复已转发的短信或应用通知",
            onBack = onDismiss,
            modifier = signalSheetModifier()
        ) {
            Spacer(Modifier.height(16.dp))
            GlassCard(padding = PaddingValues(horizontal = 16.dp, vertical = 4.dp)) {
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.AutoMirrored.Rounded.Reply,
                        contentDescription = null,
                        tint = if (enabled) accentColor() else mutedTextColor(),
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("允许远程回复", style = MaterialTheme.typography.bodyLarge)
                        Spacer(Modifier.height(1.dp))
                        Text(
                            "接收端可在详情里输入并发送回复",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    GlassSwitch(checked = enabled, onCheckedChange = ::change)
                }
            }

            Spacer(Modifier.height(16.dp))
            GlassCard(padding = PaddingValues(horizontal = 16.dp, vertical = 6.dp)) {
                ReplyInfoRow(
                    icon = Icons.AutoMirrored.Rounded.Reply,
                    title = "支持范围",
                    subtitle = "仅限已转发且发送手机通知仍在的消息，不会新建会话或选择其他联系人"
                )
                Hairline(start = 30.dp)
                ReplyInfoRow(
                    icon = Icons.Rounded.Bolt,
                    title = "回复方式",
                    subtitle = "通过原通知的快捷回复提交，不打开微信或短信界面；应用通知是否支持取决于该应用的通知"
                )
                Hairline(start = 30.dp)
                ReplyInfoRow(
                    icon = Icons.Rounded.Lock,
                    title = "安全说明",
                    subtitle = "仅同一 ntfy 主题配对的 AirBridge 接收端可回复，关闭开关立即失效"
                )
            }

            Spacer(Modifier.height(14.dp))
            Text(
                "修改后立即生效，只影响之后转发的消息。",
                style = MaterialTheme.typography.labelSmall,
                color = mutedTextColor()
            )
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun ReplyInfoRow(icon: ImageVector, title: String, subtitle: String) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 12.dp),
        verticalAlignment = Alignment.Top
    ) {
        Box(
            Modifier
                .size(30.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(accentColor().copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = accentColor(), modifier = Modifier.size(15.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.labelMedium, color = mutedTextColor())
            Spacer(Modifier.height(3.dp))
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

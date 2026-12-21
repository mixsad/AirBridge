package com.airbridge.relay.ui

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Inbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.airbridge.relay.core.EventType
import com.airbridge.relay.core.Relay
import com.airbridge.relay.data.AppDatabase
import com.airbridge.relay.data.MessageEntity
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun LogsScreen() {
    val context = LocalContext.current
    val messages by remember { AppDatabase.get(context).messageDao().recent(200) }
        .collectAsStateWithLifecycle(initialValue = emptyList())
    var filter by remember { mutableIntStateOf(0) }
    var detail by remember { mutableStateOf<MessageEntity?>(null) }

    val shown = when (filter) {
        1 -> messages.filter { it.status == MessageEntity.STATUS_SENT }
        2 -> messages.filter { it.status == MessageEntity.STATUS_FAILED }
        3 -> messages.filter { it.status == MessageEntity.STATUS_PENDING }
        else -> messages
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 22.dp, end = 22.dp, top = 10.dp, bottom = 32.dp)
    ) {
        item { PageHeader("日志") }

        item {
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GlassChip("全部", selected = filter == 0, onClick = { filter = 0 })
                GlassChip("已发送", selected = filter == 1, onClick = { filter = 1 })
                GlassChip("失败", selected = filter == 2, onClick = { filter = 2 })
                GlassChip("待发送", selected = filter == 3, onClick = { filter = 3 })
            }
        }

        if (messages.isEmpty()) {
            item {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 60.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        Icons.Rounded.Inbox,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                        modifier = Modifier.size(28.dp)
                    )
                    Spacer(Modifier.height(10.dp))
                    Text("还没有转发记录", style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "先发一条测试推送，确认另一台手机能收到。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(18.dp))
                    SmallButton(
                        text = "发测试推送",
                        onClick = { Relay.submit(context, testEvent()) }
                    )
                }
            }
        } else if (shown.isEmpty()) {
            item {
                Text(
                    "这个筛选下没有记录。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 24.dp)
                )
            }
        }

        items(shown, key = { it.id }) { message ->
            Spacer(Modifier.height(10.dp))
            Box(Modifier.animateItem()) {
                LogTile(message, onClick = { detail = message })
            }
        }
    }

    detail?.let { message ->
        MessageDetailSheet(
            type = EventType.fromWire(message.type),
            title = message.title,
            body = message.body,
            code = message.code,
            timeMillis = message.createdAt,
            note = logDetailNote(message),
            onDismiss = { detail = null }
        )
    }
}

private fun logDetailNote(message: MessageEntity): String = buildString {
    append(
        when (message.status) {
            MessageEntity.STATUS_SENT -> "已发送"
            MessageEntity.STATUS_FAILED -> "发送失败"
            else -> "待发送"
        }
    )
    if (message.attempts > 1) append("，第 ${message.attempts} 次尝试")
    if (message.sentChannels.isNotBlank()) append(" · 通道：${message.sentChannels}")
    message.lastError?.takeIf { it.isNotBlank() }?.let {
        append("\n最近错误：$it")
    }
}

@Composable
private fun LogTile(message: MessageEntity, onClick: () -> Unit) {
    val dotColor = when (message.status) {
        MessageEntity.STATUS_SENT -> SystemGreen
        MessageEntity.STATUS_FAILED -> SystemRed
        else -> SystemOrange
    }
    val statusText = when (message.status) {
        MessageEntity.STATUS_SENT -> "已发送"
        MessageEntity.STATUS_FAILED -> "失败"
        else -> "待发送"
    }
    val type = EventType.fromWire(message.type)
    val call = remember(type, message.body) {
        if (type == EventType.CALL || type == EventType.MISSED_CALL) parseCallPresentation(message.body) else null
    }

    GlassTile(onClick = onClick) {
        StatusDot(dotColor, size = 7.dp)
        Spacer(Modifier.width(13.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    message.title,
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    formatTime(message.createdAt),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (call != null) {
                Spacer(Modifier.height(4.dp))
                Text(
                    call.headline,
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    localize = false
                )
                val meta = call.listMeta(type)
                if (meta.isNotBlank()) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        meta,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            } else {
                Spacer(Modifier.height(3.dp))
                Text(
                    message.body,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    localize = false
                )
            }
            Spacer(Modifier.height(5.dp))
            Text(
                com.airbridge.relay.i18n.AppLanguage.translate(statusText) +
                    if (message.attempts > 1) {
                        com.airbridge.relay.i18n.AppLanguage.translate("，第 ${message.attempts} 次")
                    } else {
                        ""
                    },
                style = MaterialTheme.typography.labelSmall,
                color = dotColor,
                localize = false
            )
            message.lastError?.let { error ->
                Spacer(Modifier.height(3.dp))
                Text(
                    error,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    localize = false
                )
            }
        }
    }
}

private fun formatTime(timestamp: Long): String =
    SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(Date(timestamp))

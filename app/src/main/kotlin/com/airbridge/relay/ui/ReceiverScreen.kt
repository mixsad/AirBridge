package com.airbridge.relay.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.airbridge.relay.core.AppGraph
import com.airbridge.relay.core.EventType
import com.airbridge.relay.data.AppDatabase
import com.airbridge.relay.data.ReceivedEntity
import com.airbridge.relay.data.ReceiverConfig
import com.airbridge.relay.receive.NtfyReceiver
import com.airbridge.relay.send.GuideStep
import com.airbridge.relay.service.RelayService
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 接收端：把一台安卓手机变成 AirBridge 的「收件箱」。
 *
 * 订阅和发送端 ntfy 通道相同的主题，收到消息后弹本地通知并留一份记录，
 * 不需要再单独安装 ntfy 客户端。
 */
@Composable
fun ReceiverScreen(revision: Long) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val config = remember(revision) { AppGraph.settings.receiver }
    val state by NtfyReceiver.state.collectAsStateWithLifecycle()
    val lastReceivedAt by NtfyReceiver.lastReceivedAt.collectAsStateWithLifecycle()
    val messages by remember { AppDatabase.get(context).receivedDao().recent(200) }
        .collectAsStateWithLifecycle(initialValue = emptyList())

    var server by remember(config) { mutableStateOf(config.server) }
    var topic by remember(config) { mutableStateOf(config.topic) }
    var token by remember(config) { mutableStateOf(config.token) }
    var copiedId by remember { mutableLongStateOf(0L) }

    val resumeTick = rememberResumeTick()
    var permissionTick by remember { mutableIntStateOf(0) }
    val notificationsGranted = remember(resumeTick, permissionTick) {
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
    }

    val notificationPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { permissionTick++ }

    fun ensureNotificationPermission() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
        if (!granted) notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    // 从引导页「只做接收端」直接进来时还没有通知权限，这里补一次
    LaunchedEffect(Unit) {
        if (config.enabled) ensureNotificationPermission()
    }

    fun persist(enabled: Boolean) {
        val next = ReceiverConfig(enabled, server, topic, token).normalized()
        AppGraph.settings.updateReceiver { next }
        server = next.server
        topic = next.topic
        token = next.token
        if (next.enabled) RelayService.start(context)
        NtfyReceiver.apply(context)
    }

    LaunchedEffect(copiedId) {
        if (copiedId != 0L) {
            delay(1_500)
            copiedId = 0L
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            EnterFade(0) {
                GlassCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        StatusDot(statusColor(config, state), pulsing = state is NtfyReceiver.State.Connected)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text("接收模式", style = MaterialTheme.typography.titleMedium)
                            Text(
                                statusText(config, state),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        GlassSwitch(
                            checked = config.enabled,
                            onCheckedChange = { on ->
                                if (on) ensureNotificationPermission()
                                persist(enabled = on)
                            }
                        )
                    }

                    Spacer(Modifier.height(10.dp))
                    Text(
                        when {
                            !config.enabled ->
                                "打开后这台手机只收不发：订阅 ntfy 主题，把另一台 AirBridge 转来的短信、通知和来电弹成本地通知。"
                            config.topic.isBlank() ->
                                "还差一个主题。在下面填上发送端用的服务器和主题，再点「保存并连接」。"
                            else ->
                                "服务器 ${config.server} · 主题 ${config.topic}"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    if (config.enabled && !notificationsGranted) {
                        Spacer(Modifier.height(8.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "通知权限没给，收到消息不会弹通知。",
                                style = MaterialTheme.typography.bodySmall,
                                color = SystemOrange,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                "授权",
                                style = MaterialTheme.typography.labelMedium,
                                color = SystemBlue,
                                modifier = Modifier
                                    .bounceClick { ensureNotificationPermission() }
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }

                    if (lastReceivedAt > 0) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "最近收到：${formatTime(lastReceivedAt)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        item {
            EnterFade(1) {
                GlassCard {
                    Text("连接设置", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "和发送端 ntfy 通道填同一台服务器、同一个主题。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(12.dp))

                    GlassTextField(
                        value = server,
                        onValueChange = { server = it },
                        label = "服务器地址",
                        hint = "默认 https://ntfy.sh"
                    )
                    Spacer(Modifier.height(10.dp))
                    GlassTextField(
                        value = topic,
                        onValueChange = { topic = it },
                        label = "Topic",
                        hint = "和发送端填同一个，比如 my-airbridge-7x9k2"
                    )
                    Spacer(Modifier.height(10.dp))
                    GlassTextField(
                        value = token,
                        onValueChange = { token = it },
                        label = "Access Token（可选）",
                        hint = "私有主题才需要",
                        secret = true
                    )

                    Spacer(Modifier.height(14.dp))
                    GlassButton(
                        text = "保存并连接",
                        onClick = {
                            ensureNotificationPermission()
                            persist(enabled = true)
                        },
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(Modifier.height(18.dp))
                    Text("怎么搭", style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.height(6.dp))
                    GuideStepRow(
                        1,
                        GuideStep("另一台手机装 AirBridge，在「通道」里启用 ntfy，填好服务器和主题。")
                    )
                    GuideStepRow(
                        2,
                        GuideStep("这里填一模一样的服务器和主题，打开接收模式。")
                    )
                    GuideStepRow(
                        3,
                        GuideStep("接收端也要放行后台：允许自启动、电池优化设为「无限制」、最近任务加锁。")
                    )
                    Spacer(Modifier.height(10.dp))
                    TipRow("主题名等于密码。起一个别人猜不到的名字，否则别人订阅同一个主题也能收到你的短信。")
                }
            }
        }

        item {
            EnterFade(2) {
                GlassCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "收到的消息",
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.weight(1f)
                        )
                        if (messages.isNotEmpty()) {
                            Text(
                                "清空",
                                style = MaterialTheme.typography.labelMedium,
                                color = SystemBlue,
                                modifier = Modifier
                                    .bounceClick {
                                        AppGraph.scope.launch {
                                            AppDatabase.get(context).receivedDao().clear()
                                        }
                                    }
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "只保留最近 30 天，最多显示 200 条。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        if (messages.isEmpty()) {
            item {
                EnterFade(3) {
                    GlassCard {
                        Text("还没有收到消息", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "在另一台手机上发一条测试推送试试。收到后这里会出现记录，通知栏也会弹出来。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        items(messages, key = { it.id }) { item ->
            ReceivedTile(
                item = item,
                copied = copiedId == item.id,
                onCopy = { value ->
                    clipboard.setText(AnnotatedString(value))
                    copiedId = item.id
                }
            )
        }
    }
}

@Composable
private fun ReceivedTile(item: ReceivedEntity, copied: Boolean, onCopy: (String) -> Unit) {
    val type = EventType.fromWire(item.type)
    GlassTile {
        Box(
            Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(iconColor(type).copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                typeIcon(type),
                contentDescription = null,
                tint = iconColor(type),
                modifier = Modifier.size(21.dp)
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    item.title,
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    formatTime(item.receivedAt),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.height(3.dp))
            Text(
                item.body,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
            item.code?.let { code ->
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (copied) "已复制 $code" else "验证码 $code",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (copied) SystemGreen else SystemBlue
                    )
                    Spacer(Modifier.width(8.dp))
                    Icon(
                        Icons.Rounded.ContentCopy,
                        contentDescription = "复制验证码",
                        tint = SystemBlue,
                        modifier = Modifier
                            .size(16.dp)
                            .bounceClick { onCopy(code) }
                    )
                }
            }
        }
    }
}

private fun statusText(config: ReceiverConfig, state: NtfyReceiver.State): String = when {
    !config.enabled -> "关闭"
    config.topic.isBlank() -> "还没填主题"
    state is NtfyReceiver.State.Connected -> "已连接，等待消息"
    state is NtfyReceiver.State.Connecting -> "正在连接…"
    state is NtfyReceiver.State.Failed -> "连接断开，正在自动重试"
    else -> "等待连接"
}

private fun statusColor(config: ReceiverConfig, state: NtfyReceiver.State): Color = when {
    !config.enabled -> SystemOrange
    config.topic.isBlank() -> SystemOrange
    state is NtfyReceiver.State.Connected -> SystemGreen
    state is NtfyReceiver.State.Connecting -> SystemOrange
    state is NtfyReceiver.State.Failed -> SystemRed
    else -> SystemOrange
}

private fun typeIcon(type: EventType): ImageVector = when (type) {
    EventType.SMS -> Icons.Rounded.Sms
    EventType.CALL -> Icons.Rounded.Call
    EventType.MISSED_CALL -> Icons.Rounded.CallEnd
    EventType.TEST -> Icons.Rounded.Bolt
    EventType.NOTIFICATION -> Icons.Rounded.Notifications
}

private fun iconColor(type: EventType): Color = when (type) {
    EventType.SMS -> SystemBlue
    EventType.CALL -> SystemGreen
    EventType.MISSED_CALL -> SystemRed
    EventType.TEST -> SystemBlue
    EventType.NOTIFICATION -> SystemOrange
}

private fun formatTime(timestamp: Long): String =
    SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(Date(timestamp))

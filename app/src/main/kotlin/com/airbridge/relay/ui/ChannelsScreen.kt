package com.airbridge.relay.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.Chat
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Mail
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.airbridge.relay.core.AppGraph
import com.airbridge.relay.data.ChannelConfig
import com.airbridge.relay.send.SendResult
import com.airbridge.relay.send.Sender
import com.airbridge.relay.send.SenderRegistry
import kotlinx.coroutines.launch

@Composable
fun ChannelsScreen(revision: Long) {
    var editing by remember { mutableStateOf<Sender?>(null) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            GlassCard {
                Text("发送通道", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(6.dp))
                Text(
                    "至少启用一个。验证码推荐 Bark（自动进剪贴板）或邮箱（iOS 自动填充）。点任意一行配置。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        items(SenderRegistry.all(), key = { it.id }) { sender ->
            val config = remember(revision) { AppGraph.settings.channel(sender.id) }
            GlassTile(onClick = { editing = sender }) {
                Box(
                    Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(SystemBlue.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        senderIcon(sender.id),
                        contentDescription = null,
                        tint = SystemBlue,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(sender.displayName, style = MaterialTheme.typography.titleSmall)
                    Text(
                        if (sender.isConfigured(config)) sender.description else "还没配置，点开填写",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                GlassSwitch(
                    checked = config.enabled,
                    onCheckedChange = { on ->
                        AppGraph.settings.updateChannel(config.copy(enabled = on))
                    }
                )
            }
        }
    }

    editing?.let { sender -> ChannelSheet(sender, revision) { editing = null } }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ChannelSheet(sender: Sender, revision: Long, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val initial = remember(revision) { AppGraph.settings.channel(sender.id) }

    var enabled by remember { mutableStateOf(initial.enabled) }
    val values = remember { mutableStateMapOf<String, String>().apply { putAll(initial.params) } }
    var testing by remember { mutableStateOf(false) }
    var resultOk by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var extractedNote by remember { mutableStateOf<String?>(null) }

    fun currentConfig(): ChannelConfig {
        val params = values.mapValues { (paramKey, value) -> sender.normalize(paramKey, value) }
        // 清洗过的值回填到输入框，让用户看到实际存的是什么
        val changed = params.filter { (paramKey, value) -> value != values[paramKey] }
        if (changed.isNotEmpty()) {
            values.putAll(changed)
            val label = sender.params().firstOrNull { it.key == changed.keys.first() }?.label
            extractedNote = label?.let { "已从粘贴的内容里取出「$it」" }
        }
        return ChannelConfig(sender.id, enabled, params)
    }

    val guide = remember(sender) { sender.guide() }
    val tip = remember(sender) { sender.tip() }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = if (isSystemInDarkTheme()) {
            Color(0xFF1B2130).copy(alpha = 0.98f)
        } else {
            Color.White.copy(alpha = 0.98f)
        },
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        dragHandle = { BottomSheetDefaults.DragHandle() }
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .padding(bottom = 36.dp)
        ) {
            Text(sender.displayName, style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(4.dp))
            Text(
                sender.description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (guide.isNotEmpty()) {
                Spacer(Modifier.height(18.dp))
                Text("怎么配置", style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(6.dp))
                guide.forEachIndexed { index, step -> GuideStepRow(index + 1, step) }
                tip?.let {
                    Spacer(Modifier.height(10.dp))
                    TipRow(it)
                }
            }

            Spacer(Modifier.height(18.dp))
            Text("填到这里", style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(8.dp))

            sender.params().forEach { spec ->
                GlassTextField(
                    value = values[spec.key].orEmpty(),
                    onValueChange = { raw ->
                        // 输入过程中不动，保存或测试时才清洗
                        extractedNote = null
                        values[spec.key] = raw
                    },
                    label = if (spec.required) spec.label else "${spec.label}（可选）",
                    hint = spec.hint,
                    secret = spec.secret
                )
                Spacer(Modifier.height(10.dp))
            }

            extractedNote?.let { note ->
                Text(
                    note,
                    style = MaterialTheme.typography.bodySmall,
                    color = SystemBlue
                )
                Spacer(Modifier.height(10.dp))
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                GlassSwitch(checked = enabled, onCheckedChange = { enabled = it })
                Spacer(Modifier.width(10.dp))
                Text("启用这个通道", style = MaterialTheme.typography.bodyMedium)
            }

            Spacer(Modifier.height(18.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                GlassButton(
                    text = "保存",
                    onClick = {
                        AppGraph.settings.updateChannel(currentConfig())
                        onDismiss()
                    },
                    modifier = Modifier.weight(1f),
                    icon = Icons.Rounded.Check
                )
                GlassButton(
                    text = if (testing) "发送中…" else "测试",
                    onClick = {
                        val config = currentConfig()
                        testing = true
                        message = null
                        scope.launch {
                            val result = sender.send(context, testEvent(), config)
                            testing = false
                            resultOk = result is SendResult.Ok
                            message = when (result) {
                                is SendResult.Ok -> "测试发送成功"
                                is SendResult.Err -> "测试失败：${result.message}"
                            }
                        }
                    },
                    modifier = Modifier.weight(1f),
                    enabled = !testing,
                    primary = false,
                    icon = Icons.Rounded.Bolt
                )
            }

            message?.let {
                Spacer(Modifier.height(12.dp))
                Text(
                    it,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (resultOk) SystemGreen else MaterialTheme.colorScheme.error
                )
            }
        }
    }
}

private fun senderIcon(id: String): ImageVector = when (id) {
    "bark" -> Icons.Rounded.Notifications
    "feishu" -> Icons.Rounded.Chat
    "wecom" -> Icons.Rounded.Groups
    "dingtalk" -> Icons.Rounded.Campaign
    "telegram" -> Icons.AutoMirrored.Rounded.Send
    "ntfy" -> Icons.Rounded.Campaign
    "email" -> Icons.Rounded.Mail
    else -> Icons.Rounded.Link
}

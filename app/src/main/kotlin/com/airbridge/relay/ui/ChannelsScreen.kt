package com.airbridge.relay.ui

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.Chat
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Mail
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.airbridge.relay.core.AppGraph
import com.airbridge.relay.core.MessageQueue
import com.airbridge.relay.data.ChannelConfig
import com.airbridge.relay.send.NtfyTopic
import com.airbridge.relay.send.ParamInput
import com.airbridge.relay.send.SendResult
import com.airbridge.relay.send.Sender
import com.airbridge.relay.send.SenderRegistry
import kotlinx.coroutines.launch

@Composable
fun ChannelsScreen(revision: Long) {
    var editing by remember { mutableStateOf<Sender?>(null) }
    var autoEnable by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 22.dp, end = 22.dp, top = 10.dp, bottom = 32.dp)
    ) {
        item { PageHeader("通道") }
        item {
            Spacer(Modifier.height(6.dp))
            Text(
                "可以同时启用多个通道：例如主力机和电脑端会同时收到。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        item {
            Spacer(Modifier.height(20.dp))
            val senders = SenderRegistry.all()
            GlassCard(padding = PaddingValues(horizontal = 16.dp, vertical = 4.dp)) {
                senders.forEachIndexed { index, sender ->
                    val config = remember(revision) { AppGraph.settings.channel(sender.id) }
                    ChannelRow(
                        sender = sender,
                        config = config,
                        onClick = {
                            autoEnable = false
                            editing = sender
                        },
                        onToggle = { on ->
                            if (on) {
                                // 未启用的通道点右侧开关：直接进配置页，并预先打开启用开关
                                autoEnable = true
                                editing = sender
                            } else {
                                AppGraph.settings.updateChannel(config.copy(enabled = false))
                            }
                        }
                    )
                    if (index < senders.lastIndex) Hairline(start = 33.dp)
                }
            }
        }
    }

    editing?.let { sender ->
        ChannelSheet(sender, revision, autoEnable = autoEnable) { editing = null }
    }
}

/** 通道行：线型图标 + 名字和状态 + 开关，整行可点进配置。 */
@Composable
private fun ChannelRow(
    sender: Sender,
    config: ChannelConfig,
    onClick: () -> Unit,
    onToggle: (Boolean) -> Unit
) {
    SurfaceRow(onClick = onClick) {
        Icon(
            senderIcon(sender.id),
            contentDescription = null,
            tint = if (config.enabled) accentColor() else mutedTextColor(),
            modifier = Modifier.size(20.dp)
        )
        Spacer(Modifier.width(13.dp))
        Column(Modifier.weight(1f)) {
            Text(sender.displayName, style = MaterialTheme.typography.bodyLarge)
            Text(
                when {
                    config.enabled -> "已启用"
                    sender.isConfigured(config) -> "已关闭"
                    else -> "未配置"
                },
                style = MaterialTheme.typography.bodySmall,
                color = mutedTextColor()
            )
        }
        GlassSwitch(checked = config.enabled, onCheckedChange = onToggle)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ChannelSheet(
    sender: Sender,
    revision: Long,
    autoEnable: Boolean = false,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val initial = remember(revision) { AppGraph.settings.channel(sender.id) }

    var enabled by remember { mutableStateOf(initial.enabled || autoEnable) }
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

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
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
                .padding(bottom = 36.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.revealOnEnter(0)
            ) {
                Icon(
                    senderIcon(sender.id),
                    contentDescription = null,
                    tint = accentColor(),
                    modifier = Modifier.size(24.dp)
                )
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(sender.displayName, style = MaterialTheme.typography.titleLarge)
                    Text(
                        sender.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (guide.isNotEmpty()) {
                Spacer(Modifier.height(18.dp))
                Column(Modifier.revealOnEnter(1)) {
                    Text("怎么配置", style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.height(6.dp))
                    guide.forEachIndexed { index, step -> GuideStepRow(index + 1, step) }
                    tip?.let {
                        Spacer(Modifier.height(10.dp))
                        TipRow(it)
                    }
                }
            }

            Spacer(Modifier.height(18.dp))
            Text(
                if (sender.id == "desktop") "配对电脑" else "填到这里",
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.revealOnEnter(2)
            )
            Spacer(Modifier.height(8.dp))

            if (sender.id == "desktop") {
                DesktopPairingCard(
                    params = values.toMap(),
                    onPaired = { paired ->
                        values.clear()
                        values.putAll(paired)
                        enabled = true
                        extractedNote = null
                        message = "配对成功，可以发送测试了"
                        resultOk = true
                        AppGraph.settings.updateChannel(ChannelConfig(sender.id, true, paired))
                    }
                )
            } else {
                sender.params().forEach { spec ->
                    GlassTextField(
                        value = values[spec.key].orEmpty(),
                        onValueChange = { raw ->
                            // 输入过程中不动，保存或测试时才清洗；Topic 这类参数在输入时就挡住非法字符
                            extractedNote = null
                            values[spec.key] = when (spec.input) {
                                ParamInput.TOPIC -> NtfyTopic.filterInput(raw)
                                null -> raw
                            }
                        },
                        label = if (spec.required) spec.label else "${spec.label}（可选）",
                        hint = spec.hint,
                        secret = spec.secret
                    )
                    Spacer(Modifier.height(10.dp))
                }
            }

            extractedNote?.let { note ->
                Text(
                    note,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.height(10.dp))
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.revealOnEnter(3)
            ) {
                GlassSwitch(checked = enabled, onCheckedChange = { enabled = it })
                Spacer(Modifier.width(10.dp))
                Text("启用这个通道", style = MaterialTheme.typography.bodyMedium)
            }

            Spacer(Modifier.height(18.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.revealOnEnter(4)
            ) {
                GlassButton(
                    text = "保存",
                    onClick = {
                        AppGraph.settings.updateChannel(currentConfig())
                        AppGraph.scope.launch { MessageQueue.flush(context.applicationContext) }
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
                            val result = runCatching { sender.send(context, testEvent(), config) }
                                .getOrElse { SendResult.Err(it.message ?: "发送失败") }
                            testing = false
                            resultOk = result is SendResult.Ok
                            if (result is SendResult.Ok) {
                                // 测试成功后直接保存并启用，避免用户以为已生效却忘了点保存
                                enabled = true
                                AppGraph.settings.updateChannel(config.copy(enabled = true))
                                AppGraph.scope.launch { MessageQueue.flush(context.applicationContext) }
                                message = "测试发送成功，已保存并启用这个通道"
                            } else {
                                message = "测试失败：${(result as SendResult.Err).message}"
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
    "desktop" -> Icons.Rounded.Computer
    "email" -> Icons.Rounded.Mail
    else -> Icons.Rounded.Link
}

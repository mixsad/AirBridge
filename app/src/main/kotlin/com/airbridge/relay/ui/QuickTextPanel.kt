package com.airbridge.relay.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.airbridge.relay.core.AppGraph
import com.airbridge.relay.core.EventType
import com.airbridge.relay.core.RelayEvent
import com.airbridge.relay.i18n.AppLanguage
import com.airbridge.relay.send.SendResult
import com.airbridge.relay.send.Sender
import com.airbridge.relay.send.SenderRegistry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal const val QUICK_TEXT_MAX_LENGTH = 1000

/** 主力机与电脑端是最常用的目标，排在通道选择的最前面。 */
private val QUICK_TEXT_CHANNEL_ORDER = listOf("bark", "ntfy", "desktop")

internal fun orderTextChannels(senders: List<Sender>): List<Sender> =
    senders.sortedBy { sender ->
        QUICK_TEXT_CHANNEL_ORDER.indexOf(sender.id).let { if (it == -1) QUICK_TEXT_CHANNEL_ORDER.size else it }
    }

/** 手动发送的文字：用户主动发出，不参与过滤规则，类型记为「文字消息」。 */
internal fun textRelayEvent(text: String): RelayEvent = RelayEvent(
    type = EventType.TEXT,
    source = "text",
    title = AppLanguage.translate("文字消息"),
    body = text.trim()
)

/**
 * 传输页里的「发送文字」：输入一段文字，通过选定的已启用通道发给主力机或电脑。
 * 与消息转发共用同一套通道配置，但只走选中的那一个通道，并当场给出成功 / 失败反馈。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun QuickTextPanel() {
    val revision by AppGraph.settings.revision.collectAsStateWithLifecycle()
    val receiverRole = remember(revision) { AppGraph.settings.receiverRole }
    // 接收端没有通道配置入口，不显示发送区
    if (receiverRole) return
    val context = LocalContext.current
    val senders = remember(revision) { orderTextChannels(SenderRegistry.enabled(AppGraph.settings)) }
    var text by rememberSaveable { mutableStateOf("") }
    var selectedId by rememberSaveable { mutableStateOf("") }
    var sending by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<String?>(null) }
    var statusOk by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val selected = senders.firstOrNull { it.id == selectedId } ?: senders.firstOrNull()

    Column(Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                Icons.AutoMirrored.Rounded.Send,
                contentDescription = null,
                tint = accentColor(),
                modifier = Modifier.size(21.dp)
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("发送文字", style = MaterialTheme.typography.titleMedium)
                Text(
                    "通过选定的通道发到主力机或电脑",
                    style = MaterialTheme.typography.bodySmall,
                    color = mutedTextColor()
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        if (senders.isEmpty()) {
            Text(
                "还没有启用的通道，先在「通道」里配置并启用",
                style = MaterialTheme.typography.bodySmall,
                color = mutedTextColor()
            )
        } else {
            GlassTextField(
                value = text,
                onValueChange = {
                    text = it.take(QUICK_TEXT_MAX_LENGTH)
                    status = null
                },
                label = "",
                hint = "输入要发送的文字…",
                singleLine = false,
                maxLines = 5
            )
            if (text.isNotEmpty()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    "${text.length} / $QUICK_TEXT_MAX_LENGTH",
                    style = MaterialTheme.typography.labelSmall,
                    color = mutedTextColor(),
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = TextAlign.End,
                    localize = false
                )
            }
            if (senders.size > 1) {
                Spacer(Modifier.height(12.dp))
                Text("发送通道", style = MaterialTheme.typography.labelSmall, color = mutedTextColor())
                Spacer(Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    senders.forEach { sender ->
                        GlassChip(
                            text = sender.displayName,
                            selected = sender.id == selected?.id,
                            onClick = {
                                selectedId = sender.id
                                status = null
                            }
                        )
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            val buttonLabel = when {
                sending -> AppLanguage.translate("发送中…")
                selected != null -> AppLanguage.translate(
                    "发送给 ${AppLanguage.translate(selected.displayName)}"
                )
                else -> AppLanguage.translate("发送")
            }
            GlassButton(
                text = buttonLabel,
                onClick = {
                    val target = selected ?: return@GlassButton
                    val body = text.trim()
                    if (body.isEmpty() || sending) return@GlassButton
                    sending = true
                    status = null
                    scope.launch {
                        val config = AppGraph.settings.channel(target.id)
                        val appContext = context.applicationContext
                        val result = runCatching {
                            val event = com.airbridge.relay.core.DeviceSignature.applyCurrent(textRelayEvent(body))
                            withContext(Dispatchers.IO) { target.send(appContext, event, config) }
                        }.getOrElse { SendResult.Err(it.message ?: it.javaClass.simpleName) }
                        sending = false
                        statusOk = result is SendResult.Ok
                        if (result is SendResult.Ok) {
                            text = ""
                            status = "已发送"
                        } else {
                            status = "发送失败：${(result as SendResult.Err).message}"
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                enabled = selected != null && text.isNotBlank() && !sending,
                icon = Icons.AutoMirrored.Rounded.Send
            )
            status?.let { message ->
                Spacer(Modifier.height(10.dp))
                Text(
                    message,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (statusOk) SystemGreen else MaterialTheme.colorScheme.error
                )
            }
        }
    }
}

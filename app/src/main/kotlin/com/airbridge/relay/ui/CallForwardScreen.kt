package com.airbridge.relay.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.airbridge.relay.core.AppGraph
import com.airbridge.relay.data.CallForwardConfig
import com.airbridge.relay.telephony.CallForwardingManager

@Composable
fun CallForwardScreen(revision: Long) {
    val context = LocalContext.current
    val config = remember(revision) { AppGraph.settings.callForward }
    val active = remember(revision) { AppGraph.settings.callForwardActive }
    val slots = remember { CallForwardingManager.simSlots(context) }

    var number by remember(revision) { mutableStateOf(config.targetNumber) }
    var message by remember(revision) { mutableStateOf(config.lastMessage) }
    var busy by remember { mutableStateOf(false) }

    fun run(action: CallForwardingManager.Action) {
        if (busy) return
        val target = number.trim()
        if (action == CallForwardingManager.Action.ACTIVATE && target.isBlank()) {
            message = "请先填写 iPhone 的号码"
            return
        }
        val mmi = CallForwardingManager.mmi(action, config.mode, target)
        busy = true
        message = "正在执行 $mmi …"
        CallForwardingManager.execute(context, config.simSlot, mmi) { outcome ->
            busy = false
            message = outcome.message
            when {
                outcome.failed -> Unit
                action == CallForwardingManager.Action.ACTIVATE -> AppGraph.settings.setCallForwardActive(true)
                action == CallForwardingManager.Action.CANCEL -> AppGraph.settings.setCallForwardActive(false)
                else -> Unit
            }
            AppGraph.settings.updateCallForward { it.copy(targetNumber = target, lastMessage = outcome.message) }
        }
    }

    fun cancelAll() {
        if (busy) return
        busy = true
        message = "正在依次关闭无条件 / 无应答 / 遇忙 / 不可及 …"
        CallForwardingManager.cancelAll(context, config.simSlot) { outcome ->
            busy = false
            message = outcome.message
            if (!outcome.failed) AppGraph.settings.setCallForwardActive(false)
            AppGraph.settings.updateCallForward { it.copy(lastMessage = outcome.message) }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            GlassCard {
                Text("运营商呼叫转移", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(6.dp))
                Text(
                    "在运营商网络侧完成转发，这台安卓机关机也能转接。转移产生的通话按运营商规则计费，" +
                        "主叫号码通常会保留。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        item {
            GlassCard {
                GlassTextField(
                    value = number,
                    onValueChange = { number = it },
                    label = "iPhone 的号码",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone)
                )

                Spacer(Modifier.height(16.dp))
                Text("转移方式", style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GlassChip(
                        text = "无应答",
                        selected = config.mode == CallForwardConfig.MODE_NO_ANSWER,
                        onClick = {
                            AppGraph.settings.updateCallForward {
                                it.copy(mode = CallForwardConfig.MODE_NO_ANSWER)
                            }
                        }
                    )
                    GlassChip(
                        text = "无条件",
                        selected = config.mode == CallForwardConfig.MODE_ALWAYS,
                        onClick = {
                            AppGraph.settings.updateCallForward {
                                it.copy(mode = CallForwardConfig.MODE_ALWAYS)
                            }
                        }
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    if (config.mode == CallForwardConfig.MODE_NO_ANSWER) {
                        "这台手机先响铃并推送来电，没人接再转给 iPhone。"
                    } else {
                        "iPhone 立即响铃，这台手机不响，也拿不到来电号码。"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (slots.size > 1) {
                    Spacer(Modifier.height(16.dp))
                    Text("使用哪张卡", style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.height(8.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        slots.forEach { (subId, label) ->
                            GlassChip(
                                text = label,
                                selected = config.simSlot == subId,
                                onClick = {
                                    AppGraph.settings.updateCallForward { it.copy(simSlot = subId) }
                                }
                            )
                        }
                    }
                }

                Spacer(Modifier.height(18.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    GlassButton(
                        text = if (busy) "执行中…" else "开通",
                        onClick = { run(CallForwardingManager.Action.ACTIVATE) },
                        modifier = Modifier.weight(1f),
                        enabled = !busy,
                        icon = Icons.Rounded.Call
                    )
                    GlassButton(
                        text = "查询",
                        onClick = { run(CallForwardingManager.Action.QUERY) },
                        modifier = Modifier.weight(1f),
                        enabled = !busy,
                        primary = false
                    )
                }

                Spacer(Modifier.height(10.dp))
                GlassButton(
                    text = if (busy) "正在关闭…" else "关闭呼叫转移",
                    onClick = ::cancelAll,
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !busy,
                    primary = false,
                    icon = Icons.Rounded.CallEnd
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    "会依次取消无条件、无应答、遇忙、不可及四项，大约需要 5 秒。" +
                        "只取消当前选中的那一种可能留下其它类型继续转移，所以默认全关。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(Modifier.height(14.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    StatusDot(if (active) SystemGreen else SystemOrange)
                    Spacer(Modifier.width(10.dp))
                    Text(
                        if (active) "应用记录：已开通" else "应用记录：未开通",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
                if (message.isNotBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        item {
            GlassCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("定时开关", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    GlassSwitch(
                        checked = config.scheduleEnabled,
                        onCheckedChange = { on ->
                            AppGraph.settings.updateCallForward { it.copy(scheduleEnabled = on) }
                        }
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    "到点自动开通或取消转移，每 15 分钟检查一次，触发有几分钟误差。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    GlassButton(
                        text = "开通 ${formatMinute(config.scheduleOnMinute)}",
                        onClick = {
                            pickTime(context, config.scheduleOnMinute) { picked ->
                                AppGraph.settings.updateCallForward { it.copy(scheduleOnMinute = picked) }
                            }
                        },
                        primary = false,
                        modifier = Modifier.weight(1f),
                        icon = Icons.Rounded.Schedule
                    )
                    GlassButton(
                        text = "取消 ${formatMinute(config.scheduleOffMinute)}",
                        onClick = {
                            pickTime(context, config.scheduleOffMinute) { picked ->
                                AppGraph.settings.updateCallForward { it.copy(scheduleOffMinute = picked) }
                            }
                        },
                        primary = false,
                        modifier = Modifier.weight(1f),
                        icon = Icons.Rounded.Schedule
                    )
                }
            }
        }
    }
}

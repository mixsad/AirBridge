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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.airbridge.relay.core.AppGraph
import com.airbridge.relay.data.CallForwardConfig
import com.airbridge.relay.telephony.CallForwardingManager
import com.airbridge.relay.util.DeviceOem

@Composable
fun CallForwardScreen(revision: Long, onBack: () -> Unit) {
    val context = LocalContext.current
    val config = remember(revision) { AppGraph.settings.callForward }
    val active = remember(revision) { AppGraph.settings.callForwardActive }
    val androidReceiver = remember(revision) { AppGraph.settings.receiverIsAndroid }
    val slots = remember { CallForwardingManager.simSlots(context) }
    val effectiveSlot = remember(config.simSlot) {
        CallForwardingManager.effectiveSubId(context, config.simSlot)
    }

    // 只跟随已保存的号码，切换转移方式或定时开关时不冲掉正在输入的号码
    var number by remember(config.targetNumber) { mutableStateOf(config.targetNumber) }
    var message by remember(revision) { mutableStateOf(config.lastMessage) }
    var busy by remember { mutableStateOf(false) }

    fun run(action: CallForwardingManager.Action) {
        if (busy) return
        val raw = number.trim()
        val target = if (action == CallForwardingManager.Action.ACTIVATE) {
            if (raw.isBlank()) {
                message = if (androidReceiver) "请先填写另一台手机的号码" else "请先填写 iPhone 的号码"
                return
            }
            val normalized = CallForwardingManager.normalizeNumber(raw)
            if (normalized.isEmpty()) {
                message = "号码格式不正确，只填数字（国际号码可以 + 开头）"
                return
            }
            normalized
        } else {
            ""
        }
        val mmi = CallForwardingManager.mmi(action, config.mode, target)
        busy = true
        message = "正在执行 $mmi …"
        CallForwardingManager.execute(
            context,
            config.simSlot,
            mmi,
            checkFailureText = action != CallForwardingManager.Action.QUERY
        ) { outcome ->
            busy = false
            message = outcome.message
            when {
                outcome.failed -> Unit
                action == CallForwardingManager.Action.ACTIVATE -> AppGraph.settings.setCallForwardActive(true)
                action == CallForwardingManager.Action.CANCEL -> AppGraph.settings.setCallForwardActive(false)
                else -> Unit
            }
            AppGraph.settings.updateCallForward {
                it.copy(
                    targetNumber = if (action == CallForwardingManager.Action.ACTIVATE) target else it.targetNumber,
                    lastMessage = outcome.message
                )
            }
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
        modifier = Modifier
            .fillMaxSize()
            .imePadding(),
        contentPadding = PaddingValues(start = 22.dp, end = 22.dp, top = 10.dp, bottom = 32.dp)
    ) {
        item {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .pressFade { onBack() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "返回",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Spacer(Modifier.width(4.dp))
                Text("呼叫转移", style = MaterialTheme.typography.headlineMedium)
            }
        }

        item {
            Spacer(Modifier.height(14.dp))
            Text(
                "在运营商网络侧完成转发，这台安卓机关机也能转接。转移产生的通话按运营商规则计费，主叫号码通常会保留。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        item {
            Spacer(Modifier.height(22.dp))
            GlassCard {
                GlassTextField(
                    value = number,
                    onValueChange = { number = it },
                    label = if (androidReceiver) "另一台手机的号码" else "iPhone 的号码",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone)
                )

                Spacer(Modifier.height(16.dp))
                Text(
                    "转移方式",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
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
                        if (androidReceiver) {
                            "这台手机先响铃并推送来电，没人接再转给另一台手机。"
                        } else {
                            "这台手机先响铃并推送来电，没人接再转给 iPhone。"
                        }
                    } else {
                        if (androidReceiver) {
                            "另一台手机立即响铃，这台手机不响，也拿不到来电号码。"
                        } else {
                            "iPhone 立即响铃，这台手机不响，也拿不到来电号码。"
                        }
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (slots.size > 1) {
                    Spacer(Modifier.height(16.dp))
                    Text(
                        "使用哪张卡",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        slots.forEach { (subId, label) ->
                            GlassChip(
                                text = label,
                                selected = effectiveSlot == subId,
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
                Spacer(Modifier.height(10.dp))
                Text(
                    "会依次取消无条件、无应答、遇忙、不可及四项，大约需要 5 秒。只取消当前选中的那一种可能留下其它类型继续转移，所以默认全关。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (DeviceOem.isColorOs) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "ColorOS 若提示「连接问题或 MMI 码无效」：可打开拨号 → 右上角「⋮」→ 设置 → 运营商相关设置 → 来电转接 手动设置，并确认已用通话卡、已开通呼叫转移服务。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Spacer(Modifier.height(16.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    StatusDot(if (active) SystemGreen else SystemOrange, size = 8.dp)
                    Spacer(Modifier.width(8.dp))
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
            Spacer(Modifier.height(24.dp))
            SectionCaption("定时开关")
            Spacer(Modifier.height(8.dp))
            GlassCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("按时间自动开通或取消", style = MaterialTheme.typography.bodyLarge)
                        Spacer(Modifier.height(2.dp))
                        Text(
                            "每 15 分钟检查一次，触发有几分钟误差。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    GlassSwitch(
                        checked = config.scheduleEnabled,
                        onCheckedChange = { on ->
                            AppGraph.settings.updateCallForward { it.copy(scheduleEnabled = on) }
                        }
                    )
                }
                Spacer(Modifier.height(14.dp))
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

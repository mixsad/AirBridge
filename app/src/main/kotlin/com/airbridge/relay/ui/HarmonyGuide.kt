package com.airbridge.relay.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.airbridge.relay.util.Perms

/**
 * 鸿蒙 3.0 / 4.0（华为 / 荣耀）后台保活引导。
 *
 * 鸿蒙在锁屏后对后台管控较严：没有在「应用启动管理」里手动放行时，
 * 常驻前台服务也可能被回收。这里用 3 步卡片给出可直达的设置入口，
 * 并在状态页服务未运行时给出明显提示。
 */
@Composable
fun HarmonyKeepAliveCard(
    listening: Boolean,
    serviceRunning: Boolean,
    onClick: () -> Unit
) {
    val accent = accentColor()
    val warn = listening && !serviceRunning
    val tint = if (warn) SystemOrange else accent
    GlassCard(onClick = onClick, padding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp, vertical = 14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(13.dp))
                    .background(tint.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Rounded.Shield,
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.size(21.dp)
                )
            }
            Spacer(Modifier.width(13.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (warn) "鸿蒙服务可能被回收" else "鸿蒙后台保活",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        "3 步设置",
                        style = MaterialTheme.typography.labelSmall,
                        color = tint,
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(tint.copy(alpha = 0.10f))
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
                Spacer(Modifier.height(3.dp))
                Text(
                    if (warn) {
                        "按步骤放行后台，避免锁屏后服务被系统回收"
                    } else {
                        "鸿蒙 3.0 / 4.0 锁屏后容易掉服务，点开按步骤放行"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.width(8.dp))
            Icon(
                Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = mutedTextColor().copy(alpha = 0.6f),
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

/** 状态页点开鸿蒙保活卡片后的底部弹层。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HarmonyGuideSheet(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val resumeTick = rememberResumeTick()
    val batteryOk = remember(resumeTick) { Perms.snapshot(context).ignoreBatteryOptimizations }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = sheetColor(),
        shape = SheetShape,
        dragHandle = { BottomSheetDefaults.DragHandle() }
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .padding(bottom = 28.dp)
        ) {
            Row(
                Modifier.revealOnEnter(0),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    Modifier
                        .size(46.dp)
                        .clip(RoundedCornerShape(15.dp))
                        .background(accentColor().copy(alpha = 0.12f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Rounded.Shield,
                        contentDescription = null,
                        tint = accentColor(),
                        modifier = Modifier.size(23.dp)
                    )
                }
                Spacer(Modifier.width(13.dp))
                Column(Modifier.weight(1f)) {
                    Text("鸿蒙后台保活", style = MaterialTheme.typography.titleLarge)
                    Spacer(Modifier.height(2.dp))
                    Text(
                        "鸿蒙 3.0 / 4.0 锁屏后容易回收服务",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
            HarmonySteps(
                batteryOk = batteryOk,
                onOpenAutoStart = { Perms.openAutoStart(context) },
                onOpenBatterySettings = { Perms.openBatterySettings(context) },
                onIgnoreBattery = { Perms.requestIgnoreBatteryOptimizations(context) },
                modifier = Modifier.revealOnEnter(1)
            )
            Spacer(Modifier.height(12.dp))
            HarmonyTip()
            Spacer(Modifier.height(18.dp))
            GlassButton(
                text = "知道了",
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth(),
                icon = Icons.Rounded.Check
            )
        }
    }
}

/** 引导「后台放行」步骤里的鸿蒙专用内容。 */
@Composable
fun HarmonyBackgroundGuide(
    batteryOk: Boolean,
    hideFromRecents: Boolean,
    onToggleHideFromRecents: (Boolean) -> Unit
) {
    val context = LocalContext.current
    GlassCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(15.dp))
                    .background(accentColor().copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Rounded.Shield,
                    contentDescription = null,
                    tint = accentColor(),
                    modifier = Modifier.size(23.dp)
                )
            }
            Spacer(Modifier.width(13.dp))
            Column(Modifier.weight(1f)) {
                Text("鸿蒙后台保活", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(2.dp))
                Text(
                    "鸿蒙 3.0 / 4.0 锁屏后容易回收服务",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        Text(
            "按下面 3 步放行后台；设置完回到 AirBridge，状态页显示「运行中」即可。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
    Spacer(Modifier.height(12.dp))
    HarmonySteps(
        batteryOk = batteryOk,
        onOpenAutoStart = { Perms.openAutoStart(context) },
        onOpenBatterySettings = { Perms.openBatterySettings(context) },
        onIgnoreBattery = { Perms.requestIgnoreBatteryOptimizations(context) }
    )
    Spacer(Modifier.height(12.dp))
    GlassCard(padding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp, vertical = 4.dp)) {
        SurfaceRow(onClick = { onToggleHideFromRecents(!hideFromRecents) }) {
            Icon(
                Icons.Rounded.VisibilityOff,
                contentDescription = null,
                tint = accentColor(),
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.width(13.dp))
            Column(Modifier.weight(1f)) {
                Text("隐藏后台", style = MaterialTheme.typography.titleSmall)
                Text(
                    if (hideFromRecents) {
                        "鸿蒙上隐藏后无法在最近任务锁定，建议关闭"
                    } else {
                        "不出现在最近任务列表；本机建议保持关闭，改用最近任务锁定"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (hideFromRecents) {
                        SystemOrange
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
            }
            GlassSwitch(checked = hideFromRecents, onCheckedChange = onToggleHideFromRecents)
        }
        Hairline(start = 33.dp)
        HarmonyTip()
    }
}

@Composable
private fun HarmonySteps(
    batteryOk: Boolean,
    onOpenAutoStart: () -> Unit,
    onOpenBatterySettings: () -> Unit,
    onIgnoreBattery: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        HarmonyStepCard(
            number = "1",
            title = "启动管理设为手动",
            body = "设置 → 应用和服务 → 应用启动管理 → AirBridge：关闭「自动管理」，打开允许自启动、允许关联启动、允许后台活动。"
        ) {
            HarmonyActionChip("打开启动管理", Icons.Rounded.OpenInNew, onOpenAutoStart)
        }
        HarmonyStepCard(
            number = "2",
            title = "电池与休眠联网",
            body = "设置 → 电池 → 更多电池设置 → 打开「休眠时始终保持网络连接」，关闭省电模式；耗电管理里允许后台活动。"
        ) {
            if (batteryOk) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        tint = SystemGreen,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        "电池优化已放行",
                        style = MaterialTheme.typography.labelMedium,
                        color = SystemGreen
                    )
                }
            } else {
                HarmonyActionChip(
                    "忽略电池优化",
                    Icons.Rounded.BatteryChargingFull,
                    onIgnoreBattery
                )
            }
            HarmonyActionChip("电池设置", Icons.Rounded.Tune, onOpenBatterySettings)
        }
        HarmonyStepCard(
            number = "3",
            title = "最近任务锁定",
            body = "打开最近任务，下拉 AirBridge 卡片加锁；鸿蒙上建议不要开启「隐藏后台」，否则无法锁定。"
        )
    }
}

@Composable
private fun HarmonyStepCard(
    number: String,
    title: String,
    body: String,
    actions: (@Composable RowScope.() -> Unit)? = null
) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(fillColor().copy(alpha = 0.78f))
            .padding(14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(accentColor().copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    number,
                    style = MaterialTheme.typography.labelMedium,
                    color = accentColor(),
                    fontWeight = FontWeight.SemiBold
                )
            }
            Spacer(Modifier.width(9.dp))
            Text(
                title,
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.weight(1f)
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(
            body,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (actions != null) {
            Spacer(Modifier.height(10.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                content = actions
            )
        }
    }
}

@Composable
private fun HarmonyActionChip(label: String, icon: ImageVector, onClick: () -> Unit) {
    Row(
        Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(accentColor().copy(alpha = 0.12f))
            .bounceClick(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = accentColor(),
            modifier = Modifier.size(14.dp)
        )
        Spacer(Modifier.width(4.dp))
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            color = accentColor()
        )
    }
}

@Composable
private fun HarmonyTip() {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.Top
    ) {
        Icon(
            Icons.Rounded.Info,
            contentDescription = null,
            tint = mutedTextColor(),
            modifier = Modifier.size(16.dp)
        )
        Spacer(Modifier.width(8.dp))
        Text(
            "如果仍然掉服务：手机管家 → 清理加速 → 把 AirBridge 加入白名单。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

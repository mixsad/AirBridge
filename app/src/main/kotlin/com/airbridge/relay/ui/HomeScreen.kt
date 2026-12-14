package com.airbridge.relay.ui

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.List
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Inbox
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.airbridge.relay.core.AppGraph
import com.airbridge.relay.core.MessageQueue
import com.airbridge.relay.core.Relay
import com.airbridge.relay.data.AppDatabase
import com.airbridge.relay.data.Rules
import com.airbridge.relay.receive.NtfyReceiver
import com.airbridge.relay.service.RelayService
import com.airbridge.relay.telephony.CallForwardingManager
import com.airbridge.relay.util.Perms
import kotlinx.coroutines.launch

enum class InfoTopic(val title: String, val body: String) {
    SERVICE(
        "前台服务",
        "通知栏里那条常驻通知就是它。它告诉系统这个 App 需要一直运行，锁屏后不会被立刻回收。"
    ),
    SMS(
        "短信权限",
        "用来接收系统短信广播，不需要把 AirBridge 设为默认短信应用。"
    ),
    NOTIFICATION_LISTENER(
        "通知使用权",
        "读取其他 App 的通知，同时也是系统电话应用不给号码时的备用来源。"
    ),
    POST_NOTIFICATIONS(
        "通知权限",
        "接收端靠它把收到的消息弹到通知栏。没有这个权限，界面里能看到记录，但手机不会亮屏提醒。"
    ),
    PHONE(
        "电话权限",
        "电话状态用来知道有电话打进来；通话记录用来读来电号码；拨打电话用来发指令设置呼叫转移。"
    ),
    BATTERY(
        "电池优化",
        "小米和荣耀会在锁屏后清理后台。允许忽略电池优化，服务才能一直活着。"
    )
}

@Composable
fun HomeScreen(revision: Long, onNavigate: (Tab) -> Unit, onOpenSettings: () -> Unit) {
    val context = LocalContext.current
    val resumeTick = rememberResumeTick()
    var permissionTick by remember { mutableIntStateOf(0) }
    var info by remember { mutableStateOf<InfoTopic?>(null) }

    val status = remember(resumeTick, revision, permissionTick) { Perms.snapshot(context) }
    val state = rememberSetupState(revision, resumeTick + permissionTick)
    val rules = remember(revision) { AppGraph.settings.rules }
    val receiverMode = remember(revision) { AppGraph.settings.receiver.enabled }
    val receiverState by NtfyReceiver.state.collectAsStateWithLifecycle()
    val pending by remember { AppDatabase.get(context).messageDao().pendingCount() }
        .collectAsStateWithLifecycle(initialValue = 0)

    // 权限弹窗的按钮在屏幕底部，弹窗切换的空隙里连点会落到下面的按钮上，
    // 所以请求进行中和刚结束的一小段时间不响应。
    var permissionInFlight by remember { mutableStateOf(false) }
    var guardUntil by remember { mutableLongStateOf(0L) }

    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        permissionTick++
        permissionInFlight = false
        guardUntil = System.currentTimeMillis() + PERMISSION_COOLDOWN_MILLIS
    }

    fun requestPermissions(permissions: Array<String>) {
        if (permissionInFlight || System.currentTimeMillis() < guardUntil) return
        permissionInFlight = true
        launcher.launch(permissions)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                Box(
                    Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(
                            if (isAppDark()) Color.White.copy(0.12f) else Color.White.copy(0.74f)
                        )
                        .border(
                            1.dp,
                            if (isAppDark()) Color.White.copy(0.22f) else Color.White.copy(0.9f),
                            CircleShape
                        )
                        .bounceClick { onOpenSettings() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Rounded.Settings,
                        contentDescription = "设置",
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
        item { EnterFade(0) { HeroCard(status.serviceRunning, pending, rules.paused, receiverMode, receiverState) } }
        if (!receiverMode) {
            item { EnterFade(1) { NextStepCard(state, onNavigate, permissionInFlight, ::requestPermissions) } }
            item { EnterFade(2) { ToggleCard(rules) } }
            item { EnterFade(3) { CallForwardCard(revision) { onNavigate(Tab.CALL_FORWARD) } } }
        }
        item { EnterFade(4) { QuickActionCard(onNavigate, receiverMode) } }
        item { EnterFade(5) { HealthCard(status, receiverMode, ::requestPermissions) { info = it } } }
    }

    info?.let { topic -> InfoSheet(topic.title, topic.body) { info = null } }
}

@Composable
private fun HeroCard(
    running: Boolean,
    pending: Int,
    paused: Boolean,
    receiverMode: Boolean,
    receiverState: NtfyReceiver.State
) {
    val context = LocalContext.current
    val connected = receiverState is NtfyReceiver.State.Connected

    val title = when {
        !running -> "服务没启动"
        receiverMode && connected -> "正在接收"
        receiverMode -> "接收端未连接"
        paused -> "已暂停转发"
        else -> "正在监听"
    }
    val subtitle = when {
        !running -> "点下面的按钮把它拉起来"
        receiverMode && connected -> "短信 · 通知 · 来电，来自另一台手机"
        receiverMode -> "到「接收」页检查服务器和主题"
        paused -> "服务在跑，但消息不往外发"
        pending > 0 -> "有 $pending 条待发送"
        else -> "短信 · 通知 · 来电"
    }
    val dotColor = when {
        !running -> SystemOrange
        receiverMode -> if (connected) SystemGreen else SystemOrange
        paused -> SystemOrange
        else -> SystemGreen
    }

    GlassCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .background(Brush.linearGradient(listOf(SystemBlue, SystemCyan))),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    if (receiverMode) Icons.Rounded.Inbox else Icons.Rounded.SwapHoriz,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(32.dp)
                )
            }
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    StatusDot(dotColor, pulsing = running && !paused && (!receiverMode || connected))
                    Spacer(Modifier.width(8.dp))
                    Text(title, style = MaterialTheme.typography.titleMedium)
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        if (!running) {
            Spacer(Modifier.height(14.dp))
            GlassButton(
                text = "启动服务",
                onClick = { RelayService.start(context) },
                modifier = Modifier.fillMaxWidth()
            )
        } else if (receiverMode) {
            Spacer(Modifier.height(14.dp))
            GlassButton(
                text = "重新连接",
                onClick = { NtfyReceiver.apply(context) },
                modifier = Modifier.fillMaxWidth(),
                primary = false,
                icon = Icons.Rounded.Refresh
            )
        } else {
            Spacer(Modifier.height(14.dp))
            GlassButton(
                text = if (paused) "恢复转发" else "暂停转发",
                onClick = {
                    val resume = paused
                    AppGraph.settings.updateRules { it.copy(paused = !paused) }
                    // 恢复后立刻补发积压，不等下一轮定时任务
                    if (resume) AppGraph.scope.launch { MessageQueue.flush(context) }
                },
                modifier = Modifier.fillMaxWidth(),
                primary = paused,
                icon = if (paused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause
            )
        }
    }
}

/** 永远指向第一个没做完的事，全部做完就消失。 */
@Composable
private fun NextStepCard(
    state: SetupState,
    onNavigate: (Tab) -> Unit,
    permissionBusy: Boolean,
    onRequestPermissions: (Array<String>) -> Unit
) {
    val context = LocalContext.current
    val step = state.nextPending() ?: return

    val action = when (step) {
        SetupStep.PERMISSIONS -> NextAction(
            "还差几个权限",
            "短信、电话、通知权限没给全，转发会缺类型。",
            if (permissionBusy) "正在等待系统授权…" else "一键授予"
        ) { onRequestPermissions(ALL_PERMISSIONS) }

        SetupStep.NOTIFICATION_ACCESS -> NextAction(
            "打开通知使用权",
            "没有它就读不到其他 App 的通知。",
            "去开启"
        ) { Perms.openNotificationListenerSettings(context) }

        SetupStep.BACKGROUND -> NextAction(
            "放行后台运行",
            "锁屏后系统会杀掉服务，转发会中断。",
            "去设置"
        ) { Perms.requestIgnoreBatteryOptimizations(context) }

        SetupStep.CHANNEL -> NextAction(
            "还没有推送通道",
            "至少配一个，iPhone 才收得到。",
            "去配置"
        ) { onNavigate(Tab.CHANNELS) }

        else -> NextAction(
            "电话还没转接",
            "填上 iPhone 号码，开通呼叫转移。",
            "去设置"
        ) { onNavigate(Tab.CALL_FORWARD) }
    }

    GlassCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                Icons.Rounded.AutoAwesome,
                contentDescription = null,
                tint = SystemBlue,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text("下一步", style = MaterialTheme.typography.labelMedium, color = SystemBlue)
        }
        Spacer(Modifier.height(10.dp))
        Text(action.title, style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(4.dp))
        Text(
            action.body,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(14.dp))
        GlassButton(
            text = action.label,
            onClick = action.run,
            modifier = Modifier.fillMaxWidth(),
            enabled = !permissionBusy
        )
    }
}

private data class NextAction(
    val title: String,
    val body: String,
    val label: String,
    val run: () -> Unit
)

/** 呼叫转移的当前状态，带一个直接关闭的按钮，不用再进二级页。 */
@Composable
private fun CallForwardCard(revision: Long, onOpen: () -> Unit) {
    val context = LocalContext.current
    val config = remember(revision) { AppGraph.settings.callForward }
    val active = remember(revision) { AppGraph.settings.callForwardActive }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }

    GlassCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("呼叫转移", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            StatusDot(if (active) SystemGreen else SystemOrange)
            Spacer(Modifier.width(8.dp))
            Text(
                if (active) "已开通" else "未开通",
                style = MaterialTheme.typography.bodyMedium
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(
            if (config.targetNumber.isBlank()) {
                "还没设置转给哪个号码。"
            } else {
                "转给 ${config.targetNumber}·" +
                    CallForwardingManager.modeLabel(config.mode)
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            GlassButton(
                text = "去设置",
                onClick = onOpen,
                modifier = Modifier.weight(1f),
                primary = false
            )
            GlassButton(
                text = if (busy) "正在关闭…" else "关闭",
                onClick = {
                    if (busy) return@GlassButton
                    busy = true
                    message = "正在依次关闭四项转移 …"
                    CallForwardingManager.cancelAll(context, config.simSlot) { outcome ->
                        busy = false
                        message = outcome.message
                        if (!outcome.failed) AppGraph.settings.setCallForwardActive(false)
                        AppGraph.settings.updateCallForward { it.copy(lastMessage = outcome.message) }
                    }
                },
                modifier = Modifier.weight(1f),
                enabled = !busy,
                icon = Icons.Rounded.CallEnd
            )
        }

        message?.let {
            Spacer(Modifier.height(10.dp))
            Text(
                it,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun ToggleCard(rules: Rules) {
    GlassCard {
        Text("转发什么", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(6.dp))
        ToggleRow("短信 / 验证码", "银行、运营商等全部短信", rules.smsEnabled) { on ->
            AppGraph.settings.updateRules { it.copy(smsEnabled = on) }
        }
        ToggleRow("App 通知", "默认关闭，噪音多；可在「规则」里挑来源", rules.notificationEnabled) { on ->
            AppGraph.settings.updateRules { it.copy(notificationEnabled = on) }
        }
        ToggleRow("来电 / 未接来电", "只推送提醒，接听靠呼叫转移", rules.callEnabled) { on ->
            AppGraph.settings.updateRules { it.copy(callEnabled = on) }
        }
    }
}

@Composable
private fun ToggleRow(
    title: String,
    description: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(
                description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        GlassSwitch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun QuickActionCard(onNavigate: (Tab) -> Unit, receiverMode: Boolean) {
    val context = LocalContext.current
    GlassCard {
        Text("快捷操作", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(12.dp))
        if (receiverMode) {
            QuickTile(Icons.Rounded.Inbox, "接收记录", "看收到的消息和验证码") {
                onNavigate(Tab.RECEIVER)
            }
        } else {
            QuickTile(Icons.Rounded.Bolt, "发一条测试推送", "确认另一台手机能收到") {
                Relay.submit(context, testEvent())
            }
        }
        Spacer(Modifier.height(10.dp))
        QuickTile(Icons.AutoMirrored.Rounded.List, "转发记录", "看每条消息的状态和错误") {
            onNavigate(Tab.LOGS)
        }
        if (!receiverMode) {
            Spacer(Modifier.height(10.dp))
            QuickTile(Icons.Rounded.Refresh, "重新走一遍引导", "从头检查权限、通道和呼叫转移") {
                AppGraph.settings.setOnboardingDone(false)
            }
        }
    }
}

@Composable
private fun QuickTile(
    icon: ImageVector,
    title: String,
    description: String,
    onClick: () -> Unit
) {
    GlassTile(onClick = onClick) {
        Icon(icon, contentDescription = null, tint = SystemBlue, modifier = Modifier.size(24.dp))
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(
                description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Icon(
            Icons.Rounded.ChevronRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
private fun HealthCard(
    status: Perms.Snapshot,
    receiverMode: Boolean,
    onRequestPermissions: (Array<String>) -> Unit,
    onInfo: (InfoTopic) -> Unit
) {
    val context = LocalContext.current
    GlassCard {
        Text("运行状况", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(6.dp))
        Text(
            "点一行看说明，右侧按钮直接处理。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(10.dp))

        HealthRow("前台服务", status.serviceRunning, "启动", InfoTopic.SERVICE, onInfo) {
            RelayService.start(context)
        }

        if (receiverMode) {
            // 接收端不读短信、不读通知、不碰通话，只关心通知权限
            HealthRow(
                "通知权限",
                status.postNotifications,
                "授予",
                InfoTopic.POST_NOTIFICATIONS,
                onInfo
            ) { onRequestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS)) }
        } else {
            HealthRow("短信权限", status.sms, "授予", InfoTopic.SMS, onInfo) {
                onRequestPermissions(arrayOf(Manifest.permission.RECEIVE_SMS))
            }
            HealthRow(
                "通知使用权",
                status.notificationListener,
                "开启",
                InfoTopic.NOTIFICATION_LISTENER,
                onInfo
            ) { Perms.openNotificationListenerSettings(context) }

            HealthRow(
                "电话权限",
                status.phone && status.callLog && status.callPhone,
                "授予",
                InfoTopic.PHONE,
                onInfo
            ) { onRequestPermissions(ALL_PERMISSIONS) }
        }

        HealthRow(
            "电池优化",
            status.ignoreBatteryOptimizations,
            "设置",
            InfoTopic.BATTERY,
            onInfo
        ) { Perms.requestIgnoreBatteryOptimizations(context) }
    }
}

@Composable
private fun HealthRow(
    title: String,
    ok: Boolean,
    actionLabel: String,
    topic: InfoTopic,
    onInfo: (InfoTopic) -> Unit,
    onAction: () -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .bounceClick { onInfo(topic) }
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        StatusDot(if (ok) SystemGreen else SystemOrange)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(
                if (ok) "正常" else "点右侧处理，点这行看说明",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (ok) {
            Icon(
                Icons.Rounded.CheckCircle,
                contentDescription = null,
                tint = SystemGreen,
                modifier = Modifier.size(20.dp)
            )
        } else {
            Text(
                actionLabel,
                style = MaterialTheme.typography.labelMedium,
                color = SystemBlue,
                modifier = Modifier
                    .bounceClick(onClick = onAction)
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            )
        }
    }
}

private const val PERMISSION_COOLDOWN_MILLIS = 1_500L

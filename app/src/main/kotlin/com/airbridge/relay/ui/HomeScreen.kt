package com.airbridge.relay.ui

import android.Manifest
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PhoneForwarded
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.airbridge.relay.core.AppGraph
import com.airbridge.relay.core.MessageQueue
import com.airbridge.relay.core.Relay
import com.airbridge.relay.data.AppDatabase
import com.airbridge.relay.data.CallDetailOptions
import com.airbridge.relay.data.Rules
import com.airbridge.relay.i18n.AppLanguage
import com.airbridge.relay.receive.NtfyReceiver
import com.airbridge.relay.service.RelayService
import com.airbridge.relay.util.DeviceOem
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
    )
}

@Composable
fun HomeScreen(
    revision: Long,
    onNavigate: (Tab) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenCallForward: () -> Unit
) {
    val context = LocalContext.current
    val resumeTick = rememberResumeTick()
    var permissionTick by remember { mutableIntStateOf(0) }
    var guideRefreshTick by remember { mutableIntStateOf(0) }
    var info by remember { mutableStateOf<InfoTopic?>(null) }
    var showCallOptions by rememberSaveable { mutableStateOf(false) }
    var showBackgroundGuide by remember { mutableStateOf(false) }

    val status = remember(resumeTick, revision + permissionTick + guideRefreshTick) { Perms.snapshot(context) }
    val state = rememberSetupState(status, revision)
    val serviceRunning by RelayService.running.collectAsStateWithLifecycle()
    val listening = remember(revision) { AppGraph.settings.listening }
    val rules = remember(revision) { AppGraph.settings.rules }
    val receiverMode = remember(revision) { AppGraph.settings.receiverRole }
    val callForward = remember(revision) { AppGraph.settings.callForward }
    val callForwardActive = remember(revision) { AppGraph.settings.callForwardActive }
    val callOptions = remember(revision) { AppGraph.settings.callDetailOptions }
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
        if (permissionInFlight || System.currentTimeMillis() < guardUntil) {
            Toast.makeText(
                context,
                AppLanguage.translate("权限弹窗正在处理中，请稍候"),
                Toast.LENGTH_SHORT
            ).show()
            return
        }
        permissionInFlight = true
        launcher.launch(permissions)
    }

    fun startListening() {
        AppGraph.settings.setListening(true)
        AppGraph.settings.updateRules { it.copy(paused = false) }
        runCatching { RelayService.start(context) }
        AppGraph.scope.launch { MessageQueue.flush(context) }
    }

    fun stopListening() {
        AppGraph.settings.setListening(false)
        runCatching { RelayService.stop(context) }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 22.dp, end = 22.dp, top = 10.dp, bottom = 32.dp)
    ) {
        item {
            PageHeader("状态") {
                Box(
                    Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .pressFade { onOpenSettings() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Rounded.Settings,
                        contentDescription = "设置",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }

        item {
            HeroSection(
                listening = listening,
                running = serviceRunning,
                pending = pending,
                paused = rules.paused,
                receiverMode = receiverMode,
                receiverState = receiverState,
                onStartListening = ::startListening,
                onStopListening = ::stopListening
            )
        }

        item {
            Spacer(Modifier.height(14.dp))
            val (bgDone, bgTotal) = remember(status, revision) {
                backgroundGuideProgress(status, AppGraph.settings.backgroundConfirmed)
            }
            BackgroundKeepAliveCard(
                done = bgDone,
                total = bgTotal,
                serviceWarning = listening && !serviceRunning,
                huaweiLike = DeviceOem.isHuaweiLike,
                onClick = { showBackgroundGuide = true }
            )
        }

        val next = state.nextPending()
        if (next != null && next != SetupStep.BACKGROUND && !receiverMode) {
            item {
                Spacer(Modifier.height(20.dp))
                NextStepCard(
                    step = next,
                    onNavigate = onNavigate,
                    onOpenCallForward = onOpenCallForward,
                    onOpenBackgroundGuide = { showBackgroundGuide = true },
                    permissionBusy = permissionInFlight,
                    onRequestPermissions = ::requestPermissions
                )
            }
        }

        item {
            Spacer(Modifier.height(28.dp))
            SectionCaption("转发类型（蓝色表示已启用）")
            Spacer(Modifier.height(10.dp))
            ForwardControls(rules)
        }

        item {
            Spacer(Modifier.height(28.dp))
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SectionCaption("运行状况")
                Spacer(Modifier.weight(1f))
                Text(
                    "点每一行看说明",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f)
                )
            }
            Spacer(Modifier.height(10.dp))
            StatusCard(
                status = status,
                serviceRunning = serviceRunning,
                listening = listening,
                receiverMode = receiverMode,
                callForwardActive = callForwardActive,
                callForwardTarget = callForward.targetNumber,
                onInfo = { info = it },
                onOpenCallForward = onOpenCallForward,
                onRequestPermissions = ::requestPermissions,
                onStartListening = ::startListening
            )
        }

        item {
            Spacer(Modifier.height(28.dp))
            SectionCaption("来电提醒")
            Spacer(Modifier.height(10.dp))
            CallDetailEntryCard(callOptions) { showCallOptions = true }
        }
    }

    info?.let { topic -> InfoSheet(topic.title, topic.body) { info = null } }

    if (showCallOptions) {
        CallDetailOptionsSheet(revision) { showCallOptions = false }
    }

    if (showBackgroundGuide) {
        BackgroundGuideSheet(
            onDismiss = { showBackgroundGuide = false },
            onPermissionChanged = { guideRefreshTick++ }
        )
    }
}

/* ---------- 来电通知内容入口 ---------- */

@Composable
private fun CallDetailEntryCard(options: CallDetailOptions, onClick: () -> Unit) {
    val accent = accentColor()
    val items = listOf(
        Triple(options.showArea, Icons.Rounded.LocationOn, "归属地"),
        Triple(options.showTime, Icons.Rounded.Schedule, "来电时间"),
        Triple(options.showRingDuration, Icons.Rounded.Timer, "响铃时长"),
        Triple(options.showContact, Icons.Rounded.Person, "联系人"),
        Triple(options.showViaNumber, Icons.Rounded.Call, "被呼号码"),
        Triple(options.showForwarded, Icons.Rounded.PhoneForwarded, "呼叫转移")
    )
    val enabledCount = items.count { it.first }
    GlassCard(onClick = onClick, padding = PaddingValues(horizontal = 16.dp, vertical = 15.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(SystemRed.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Rounded.CallEnd,
                    contentDescription = null,
                    tint = SystemRed,
                    modifier = Modifier.size(21.dp)
                )
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "来电通知内容",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        if (enabledCount == 0) "只显示号码" else "$enabledCount/6",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (enabledCount == 0) mutedTextColor() else accent,
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(if (enabledCount == 0) fillColor() else accent.copy(alpha = 0.10f))
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
                Spacer(Modifier.height(9.dp))
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items.forEach { (on, icon, label) ->
                        Box(
                            Modifier
                                .weight(1f)
                                .height(28.dp)
                                .clip(RoundedCornerShape(9.dp))
                                .background(if (on) accent.copy(alpha = 0.12f) else fillColor().copy(alpha = 0.7f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                icon,
                                contentDescription = label,
                                tint = if (on) accent else mutedTextColor().copy(alpha = 0.4f),
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.width(10.dp))
            Icon(
                Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = mutedTextColor().copy(alpha = 0.6f),
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

/* ---------- 主视觉 ---------- */

@Composable
private fun HeroSection(
    listening: Boolean,
    running: Boolean,
    pending: Int,
    paused: Boolean,
    receiverMode: Boolean,
    receiverState: NtfyReceiver.State,
    onStartListening: () -> Unit,
    onStopListening: () -> Unit
) {
    val context = LocalContext.current
    val connected = receiverState is NtfyReceiver.State.Connected
    val active = listening && running && !paused && (!receiverMode || connected)
    val tint = when {
        !listening -> mutedTextColor()
        !running || paused || (receiverMode && !connected) -> SystemOrange
        else -> SystemGreen
    }

    val title = when {
        !listening -> "已关闭监听"
        !running -> "服务未启动"
        receiverMode && connected -> "正在接收"
        receiverMode -> "接收端未连接"
        paused -> "已暂停"
        else -> "正在监听"
    }
    val subtitle = when {
        !listening -> if (receiverMode) "服务已停止，不再接收另一台手机的消息" else "服务已停止，短信、通知和来电都不再转发"
        !running -> "服务没有运行，消息不会转出"
        receiverMode && connected -> "另一台手机的消息会弹到这里"
        receiverMode -> "到「接收」页检查服务器和主题"
        paused -> "服务仍在运行，消息暂不外发"
        pending > 0 -> "有 $pending 条消息等待发送"
        else -> "短信、通知和来电会实时转出"
    }
    val badge = when {
        !listening -> "已关闭"
        !running -> "未启动"
        receiverMode && connected -> "接收中"
        receiverMode -> "未连接"
        paused -> "已暂停"
        pending > 0 -> "待发送 $pending"
        else -> "运行中"
    }

    Spacer(Modifier.height(20.dp))
    GlassCard(corner = 28.dp, padding = PaddingValues(horizontal = 20.dp, vertical = 20.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(tint)
                    )
                    Spacer(Modifier.width(7.dp))
                    Text(
                        badge,
                        style = MaterialTheme.typography.labelMedium,
                        color = tint
                    )
                }
                Spacer(Modifier.height(10.dp))
                AnimatedContent(
                    targetState = title,
                    transitionSpec = {
                        (fadeIn(tween(130)) + slideInVertically(tween(160)) { it / 8 }) togetherWith
                            (fadeOut(tween(80)) + slideOutVertically(tween(110)) { -it / 12 })
                    },
                    label = "heroTitle"
                ) { text ->
                    Text(text, style = MaterialTheme.typography.displaySmall)
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.width(12.dp))
            SignalBeacon(active = active, tint = tint, size = 64.dp)
        }
        Spacer(Modifier.height(22.dp))
        when {
            !listening -> GlassButton(
                text = "开启监听",
                onClick = onStartListening,
                modifier = Modifier.fillMaxWidth(),
                icon = Icons.Rounded.PowerSettingsNew
            )

            !running -> Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                GlassButton(
                    text = "启动服务",
                    onClick = {
                        AppGraph.settings.setListening(true)
                        runCatching { RelayService.start(context) }
                    },
                    modifier = Modifier.weight(1f)
                )
                CloseListeningButton(onStopListening, Modifier.weight(1f))
            }

            else -> Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                when {
                    receiverMode -> GlassButton(
                        text = "重新连接",
                        onClick = { NtfyReceiver.apply(context) },
                        modifier = Modifier.weight(1f),
                        primary = false,
                        icon = Icons.Rounded.Refresh
                    )

                    paused -> GlassButton(
                        text = "恢复转发",
                        onClick = {
                            AppGraph.settings.updateRules { it.copy(paused = false) }
                            // 恢复后立刻补发积压，不等下一轮定时任务
                            AppGraph.scope.launch { MessageQueue.flush(context) }
                        },
                        modifier = Modifier.weight(1f),
                        icon = Icons.Rounded.PlayArrow
                    )

                    else -> GlassButton(
                        text = "暂停转发",
                        onClick = { AppGraph.settings.updateRules { it.copy(paused = true) } },
                        modifier = Modifier.weight(1f),
                        primary = false,
                        icon = Icons.Rounded.Pause
                    )
                }
                CloseListeningButton(onStopListening, Modifier.weight(1f))
            }
        }
    }
}

/** 一键关闭监听：停止前台服务，不再采集和转发。 */
@Composable
private fun CloseListeningButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    GlassButton(
        text = "关闭监听",
        onClick = onClick,
        modifier = modifier,
        primary = false,
        icon = Icons.Rounded.PowerSettingsNew
    )
}

/* ---------- 下一步 ---------- */

@Composable
private fun NextStepCard(
    step: SetupStep,
    onNavigate: (Tab) -> Unit,
    onOpenCallForward: () -> Unit,
    onOpenBackgroundGuide: () -> Unit,
    permissionBusy: Boolean,
    onRequestPermissions: (Array<String>) -> Unit
) {
    val context = LocalContext.current
    val action = when (step) {
        SetupStep.PERMISSIONS -> NextAction(
            "还差几个权限",
            "短信、电话和通知权限没给全，转发会缺类型。",
            if (permissionBusy) "等待中" else "一键授予"
        ) { onRequestPermissions(ALL_PERMISSIONS) }

        SetupStep.NOTIFICATION_ACCESS -> NextAction(
            "打开通知使用权",
            "没有它就读不到其他 App 的通知。",
            "去开启"
        ) { Perms.openNotificationListenerSettings(context) }

        SetupStep.BACKGROUND -> NextAction(
            "放行后台运行",
            "锁屏后系统会清理后台，转发会中断。",
            "去设置"
        ) { onOpenBackgroundGuide() }

        SetupStep.CHANNEL -> NextAction(
            "还没有推送通道",
            "至少配一个，另一台手机才收得到。",
            "去配置"
        ) { onNavigate(Tab.CHANNELS) }

        else -> NextAction(
            "电话还没转接",
            if (AppGraph.settings.receiverIsAndroid) {
                "填上另一台手机的号码，开通呼叫转移。"
            } else {
                "填上 iPhone 号码，开通呼叫转移。"
            },
            "去设置"
        ) { onOpenCallForward() }
    }

    GlassCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(action.title, style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(3.dp))
                Text(
                    action.body,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.width(12.dp))
            SmallButton(
                text = action.label,
                onClick = action.run
            )
        }
    }
}

private data class NextAction(
    val title: String,
    val body: String,
    val label: String,
    val run: () -> Unit
)

/* ---------- 转发开关 ---------- */

@Composable
private fun ForwardControls(rules: Rules) {
    GlassCard(padding = PaddingValues(horizontal = 8.dp, vertical = 16.dp)) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            RoundToggle(
                icon = Icons.Rounded.Sms,
                label = "短信",
                checked = rules.smsEnabled,
                onToggle = { on -> AppGraph.settings.updateRules { it.copy(smsEnabled = on) } }
            )
            RoundToggle(
                icon = Icons.Rounded.Notifications,
                label = "通知",
                checked = rules.notificationEnabled,
                onToggle = { on -> AppGraph.settings.updateRules { it.copy(notificationEnabled = on) } }
            )
            RoundToggle(
                icon = Icons.Rounded.Call,
                label = "来电",
                checked = rules.callEnabled,
                onToggle = { on -> AppGraph.settings.updateRules { it.copy(callEnabled = on) } }
            )
        }
    }
}

/* ---------- 运行状况 ---------- */

@Composable
private fun StatusCard(
    status: Perms.Snapshot,
    serviceRunning: Boolean,
    listening: Boolean,
    receiverMode: Boolean,
    callForwardActive: Boolean,
    callForwardTarget: String,
    onInfo: (InfoTopic) -> Unit,
    onOpenCallForward: () -> Unit,
    onRequestPermissions: (Array<String>) -> Unit,
    onStartListening: () -> Unit
) {
    val context = LocalContext.current
    GlassCard(padding = PaddingValues(horizontal = 16.dp, vertical = 4.dp)) {
        StatusRow(
            icon = Icons.Rounded.PlayArrow,
            title = "前台服务",
            ok = serviceRunning,
            actionLabel = if (listening) "启动" else "开启",
            onClick = { onInfo(InfoTopic.SERVICE) },
            onAction = {
                if (listening) RelayService.start(context) else onStartListening()
            }
        )

        if (!receiverMode) {
            Hairline(start = 32.dp)
            SurfaceRow(onClick = onOpenCallForward) {
                Icon(
                    Icons.Rounded.Call,
                    contentDescription = null,
                    tint = if (callForwardActive) SystemGreen else mutedTextColor(),
                    modifier = Modifier.size(19.dp)
                )
                Spacer(Modifier.width(13.dp))
                Text("呼叫转移", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                Text(
                    when {
                        callForwardActive -> "已开通"
                        callForwardTarget.isNotBlank() -> "已配置"
                        else -> "未设置"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = mutedTextColor()
                )
                Spacer(Modifier.width(4.dp))
                Icon(
                    Icons.Rounded.ChevronRight,
                    contentDescription = null,
                    tint = mutedTextColor().copy(alpha = 0.6f),
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        if (receiverMode) {
            Hairline(start = 32.dp)
            StatusRow(
                icon = Icons.Rounded.Notifications,
                title = "通知权限",
                ok = status.postNotifications,
                actionLabel = "授予",
                onClick = { onInfo(InfoTopic.POST_NOTIFICATIONS) },
                onAction = { onRequestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS)) }
            )
        } else {
            Hairline(start = 32.dp)
            StatusRow(
                icon = Icons.Rounded.Sms,
                title = "短信权限",
                ok = status.sms,
                actionLabel = "授予",
                onClick = { onInfo(InfoTopic.SMS) },
                onAction = { onRequestPermissions(arrayOf(Manifest.permission.RECEIVE_SMS)) }
            )
            Hairline(start = 32.dp)
            StatusRow(
                icon = Icons.Rounded.Notifications,
                title = "通知使用权",
                ok = status.notificationListener,
                actionLabel = "开启",
                onClick = { onInfo(InfoTopic.NOTIFICATION_LISTENER) },
                onAction = { Perms.openNotificationListenerSettings(context) }
            )
            Hairline(start = 32.dp)
            StatusRow(
                icon = Icons.Rounded.Call,
                title = "电话权限",
                ok = status.phone && status.callLog && status.callPhone,
                actionLabel = "授予",
                onClick = { onInfo(InfoTopic.PHONE) },
                onAction = { onRequestPermissions(ALL_PERMISSIONS) }
            )
        }

    }
}

@Composable
private fun StatusRow(
    icon: ImageVector,
    title: String,
    ok: Boolean,
    actionLabel: String,
    onClick: () -> Unit,
    onAction: () -> Unit
) {
    SurfaceRow(onClick = onClick) {
        Icon(
            icon,
            contentDescription = null,
            tint = if (ok) mutedTextColor() else SystemOrange,
            modifier = Modifier.size(19.dp)
        )
        Spacer(Modifier.width(13.dp))
        Text(title, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        if (ok) {
            Icon(
                Icons.Rounded.CheckCircle,
                contentDescription = "正常",
                tint = SystemGreen,
                modifier = Modifier
                    .size(19.dp)
                    .padding(end = 1.dp)
            )
        } else {
            Text(
                actionLabel,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .bounceClick(onClick = onAction)
                    .padding(horizontal = 8.dp, vertical = 6.dp)
            )
        }
    }
}

private const val PERMISSION_COOLDOWN_MILLIS = 1_500L

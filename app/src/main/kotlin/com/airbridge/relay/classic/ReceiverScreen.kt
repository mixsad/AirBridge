package com.airbridge.relay.classic

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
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
import androidx.compose.foundation.layout.imePadding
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
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Inbox
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextAlign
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
import com.airbridge.relay.util.DeviceOem
import com.airbridge.relay.util.ImageStore
import com.airbridge.relay.util.Perms
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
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
fun ReceiverScreen(
    revision: Long,
    active: Boolean,
    focusReceivedId: Long? = null,
    onFocusConsumed: () -> Unit = {},
    onOpenSettings: () -> Unit = {}
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val config = remember(revision) { AppGraph.settings.receiver }
    val state by NtfyReceiver.state.collectAsStateWithLifecycle()
    val lastReceivedAt by NtfyReceiver.lastReceivedAt.collectAsStateWithLifecycle()
    val messages by remember { AppDatabase.get(context).receivedDao().recent(200) }
        .collectAsStateWithLifecycle(initialValue = emptyList())

    var server by remember(config) { mutableStateOf(config.server) }
    var topic by remember(config) { mutableStateOf(config.topic) }
    var token by remember(config) { mutableStateOf(config.token) }
    var copiedId by remember { mutableLongStateOf(0L) }
    var showGuide by remember { mutableStateOf(false) }
    var detail by remember { mutableStateOf<ReceivedEntity?>(null) }
    var saveNotice by remember { mutableStateOf("") }
    var saveNoticeOk by remember { mutableStateOf(true) }
    var connectRequestId by remember { mutableIntStateOf(0) }
    var bannerMessage by remember { mutableStateOf<ReceivedEntity?>(null) }
    var showBackgroundGuide by remember { mutableStateOf(false) }
    var guideRefreshTick by remember { mutableIntStateOf(0) }
    val serviceRunning by RelayService.running.collectAsStateWithLifecycle()
    val haptics = LocalHapticFeedback.current

    // 点通知打开 App 时直达对应消息；列表还没加载出来就直接按 id 查库
    LaunchedEffect(focusReceivedId) {
        val id = focusReceivedId ?: return@LaunchedEffect
        detail = messages.firstOrNull { it.id == id }
            ?: AppDatabase.get(context).receivedDao().byId(id)
        onFocusConsumed()
    }

    val resumeTick = rememberResumeTick()
    var permissionTick by remember { mutableIntStateOf(0) }
    val notificationsGranted = remember(resumeTick, permissionTick) {
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
    }
    val backgroundStatus = remember(resumeTick, revision, permissionTick + guideRefreshTick) {
        Perms.snapshot(context)
    }
    val notificationQuiet = remember(backgroundStatus) {
        !backgroundStatus.notificationsEnabled || !backgroundStatus.inboxChannelHigh ||
            !backgroundStatus.notificationsAlerting
    }
    val backgroundReady = remember(backgroundStatus, revision) {
        backgroundGuideComplete(backgroundStatus, AppGraph.settings.backgroundConfirmed)
    }
    val backgroundProgress = remember(backgroundStatus, revision) {
        backgroundGuideProgress(backgroundStatus, AppGraph.settings.backgroundConfirmed)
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
    // 相邻页会在横滑时预加载，只有真正停到消息页才申请权限。
    LaunchedEffect(active) {
        if (active && config.enabled) ensureNotificationPermission()
    }

    fun persist(enabled: Boolean) {
        // 点按钮/开关时先收起键盘并清掉焦点，避免按钮下方的结果提示被键盘挡住
        focusManager.clearFocus()
        keyboard?.hide()
        val next = ReceiverConfig(enabled, server, topic, token).normalized()
        if (next.enabled && next.topic.isBlank()) {
            saveNoticeOk = false
            saveNotice = "请先填写 Topic"
            Toast.makeText(context.applicationContext, saveNotice, Toast.LENGTH_SHORT).show()
            return
        }
        if (next.enabled) ensureNotificationPermission()
        AppGraph.settings.updateReceiver { next }
        server = next.server
        topic = next.topic
        token = next.token
        if (next.enabled) {
            // 打开接收模式意味着要前台服务维持连接；即使之前「关闭监听」过，也一并打开总开关
            AppGraph.settings.setListening(true)
            runCatching { RelayService.start(context) }
            saveNoticeOk = true
            saveNotice = "已保存，正在连接…"
            connectRequestId++
        } else {
            // 只暂停接收，保留接收端界面和配置，方便改完主题再重新打开
            AppGraph.settings.setListening(false)
            RelayService.stop(context)
            saveNoticeOk = true
            saveNotice = "已关闭接收"
        }
        Toast.makeText(context.applicationContext, saveNotice, Toast.LENGTH_SHORT).show()
        NtfyReceiver.apply(context)
    }

    LaunchedEffect(copiedId) {
        if (copiedId != 0L) {
            delay(1_500)
            copiedId = 0L
        }
    }

    // 点「保存并连接」后，连接状态变化会同步更新按钮下方的小字，连上后显示「已连接」
    LaunchedEffect(state, config.enabled, connectRequestId) {
        if (!config.enabled || saveNotice.isBlank() || saveNotice == "请先填写 Topic") {
            return@LaunchedEffect
        }
        when (state) {
            is NtfyReceiver.State.Connected -> {
                if (saveNotice != "已连接") {
                    saveNotice = "已连接"
                    saveNoticeOk = true
                }
            }
            is NtfyReceiver.State.Failed -> {
                if (saveNotice == "已保存，正在连接…" || saveNotice == "已连接" || saveNotice == "正在重连…") {
                    saveNotice = "连接失败"
                    saveNoticeOk = false
                }
            }
            is NtfyReceiver.State.Connecting -> {
                if (saveNotice == "已连接" || saveNotice == "连接失败") {
                    saveNotice = "正在重连…"
                    saveNoticeOk = true
                }
            }
            else -> Unit
        }
    }

    // 「已关闭接收」这类临时提示自动收起，不长期挂在按钮下方
    LaunchedEffect(saveNotice) {
        if (saveNotice == "已关闭接收") {
            delay(2_500)
            if (saveNotice == "已关闭接收") saveNotice = ""
        }
    }

    // 屏幕内收到新消息时，顶部弹出一条应用内横幅；即使系统横幅被关闭也能看到提醒
    LaunchedEffect(Unit) {
        var firstEmission = true
        var latestSeenId = 0L
        AppDatabase.get(context).receivedDao().latest().collect { message ->
            if (firstEmission) {
                firstEmission = false
                latestSeenId = message?.id ?: 0L
                return@collect
            }
            if (message != null && message.id > latestSeenId) {
                latestSeenId = message.id
                bannerMessage = message
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
        }
    }

    LaunchedEffect(bannerMessage?.id) {
        val current = bannerMessage ?: return@LaunchedEffect
        delay(5_000)
        if (bannerMessage?.id == current.id) bannerMessage = null
    }

    val connected = state is NtfyReceiver.State.Connected
    val failure = (state as? NtfyReceiver.State.Failed)?.message

    Box(Modifier.fillMaxSize()) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .imePadding(),
        contentPadding = PaddingValues(start = 22.dp, end = 22.dp, top = 10.dp, bottom = 32.dp)
    ) {
        item {
            PageHeader("接收") {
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
            Spacer(Modifier.height(20.dp))
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SignalBeacon(
                    active = connected && config.enabled,
                    tint = statusColor(config, state),
                    size = 50.dp
                )
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(statusTitle(config, state), style = MaterialTheme.typography.headlineSmall)
                    Spacer(Modifier.height(2.dp))
                    Text(
                        when {
                            !config.enabled -> "订阅 ntfy 主题，把转来的消息弹成本地通知"
                            config.topic.isBlank() -> "填好服务器和主题，再点保存并连接"
                            failure != null -> "连接失败：$failure"
                            else -> "服务器 ${config.server}，主题 ${config.topic}"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.width(8.dp))
                GlassSwitch(
                    checked = config.enabled,
                    onCheckedChange = { on -> persist(enabled = on) }
                )
            }

            if (config.enabled && !notificationsGranted) {
                Spacer(Modifier.height(12.dp))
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
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .bounceClick { ensureNotificationPermission() }
                            .padding(horizontal = 8.dp, vertical = 6.dp)
                    )
                }
            }

            if (config.enabled && notificationsGranted && notificationQuiet) {
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "通知可能是静音或非重要级别，只会闪状态栏小图标，不会弹横幅。",
                        style = MaterialTheme.typography.bodySmall,
                        color = SystemOrange,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        "通知设置",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .bounceClick { Perms.openAppNotificationSettings(context) }
                            .padding(horizontal = 8.dp, vertical = 6.dp)
                    )
                }
            }

            if (config.enabled && !backgroundReady) {
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "后台保活未放行，锁屏后可能收不到推送。",
                        style = MaterialTheme.typography.bodySmall,
                        color = SystemOrange,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        "去设置",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .bounceClick { showBackgroundGuide = true }
                            .padding(horizontal = 8.dp, vertical = 6.dp)
                    )
                }
            }

            if (lastReceivedAt > 0) {
                Spacer(Modifier.height(8.dp))
                Text(
                    "最近收到 ${formatTime(lastReceivedAt)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        item {
            Spacer(Modifier.height(24.dp))
            GlassCard {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "连接设置",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        "怎么搭",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .bounceClick { showGuide = true }
                            .padding(horizontal = 8.dp, vertical = 6.dp)
                    )
                }
                Spacer(Modifier.height(12.dp))

                GlassTextField(
                    value = server,
                    onValueChange = {
                        server = it
                        saveNotice = ""
                    },
                    label = "服务器地址",
                    hint = "留空默认填写 https://ntfy.sh"
                )
                Spacer(Modifier.height(10.dp))
                GlassTextField(
                    value = topic,
                    onValueChange = {
                        topic = com.airbridge.relay.send.NtfyTopic.filterInput(it)
                        saveNotice = ""
                    },
                    label = "Topic",
                    hint = "和发送端填同一个，只支持字母、数字、- 和 _，比如 my-airbridge-7x9k2"
                )
                Spacer(Modifier.height(10.dp))
                GlassTextField(
                    value = token,
                    onValueChange = {
                        token = it
                        saveNotice = ""
                    },
                    label = "Access Token（可选）",
                    hint = "私有主题才需要",
                    secret = true
                )

                Spacer(Modifier.height(16.dp))
                GlassButton(
                    text = "保存并连接",
                    onClick = { persist(enabled = true) },
                    modifier = Modifier.fillMaxWidth()
                )
                if (saveNotice.isNotBlank()) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        saveNotice,
                        style = MaterialTheme.typography.bodySmall,
                        color = when {
                            !saveNoticeOk -> SystemRed
                            saveNotice == "正在重连…" -> SystemOrange
                            else -> SystemGreen
                        }
                    )
                }
            }
        }

        item {
            Spacer(Modifier.height(14.dp))
            val (bgDone, bgTotal) = backgroundProgress
            BackgroundKeepAliveCard(
                done = bgDone,
                total = bgTotal,
                serviceWarning = config.enabled && !serviceRunning,
                huaweiLike = DeviceOem.isHuaweiLike,
                onClick = { showBackgroundGuide = true }
            )
        }

        item {
            Spacer(Modifier.height(28.dp))
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SectionCaption("收到的消息")
                Spacer(Modifier.weight(1f))
                if (messages.isNotEmpty()) {
                    Text(
                        "清空",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .bounceClick {
                                AppGraph.scope.launch {
                                    AppDatabase.get(context).receivedDao().clear()
                                    ImageStore.clearDir(context, ImageStore.inboxDir(context))
                                }
                            }
                            .padding(horizontal = 8.dp, vertical = 6.dp)
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
        }

        if (messages.isEmpty()) {
            item {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(vertical = 28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        Icons.Rounded.Inbox,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                        modifier = Modifier.size(28.dp)
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "还没有收到消息",
                        style = MaterialTheme.typography.titleSmall
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "在另一台手机上发一条测试推送试试。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }

        items(messages, key = { it.id }) { item ->
            Box(Modifier.animateItem()) {
                ReceivedTile(
                    item = item,
                    copied = copiedId == item.id,
                    onOpen = { detail = item },
                    onCopy = { value ->
                        clipboard.setText(AnnotatedString(value))
                        copiedId = item.id
                    }
                )
            }
            Spacer(Modifier.height(10.dp))
        }
    }

        AnimatedVisibility(
            visible = bannerMessage != null,
            enter = slideInVertically(tween(200)) { -it } + fadeIn(tween(150)),
            exit = slideOutVertically(tween(160)) { -it } + fadeOut(tween(120)),
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            bannerMessage?.let { item ->
                GlassCard(
                    onClick = {
                        detail = item
                        bannerMessage = null
                    },
                    solid = true,
                    padding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(accentColor().copy(alpha = 0.12f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                typeIcon(EventType.fromWire(item.type)),
                                contentDescription = null,
                                tint = accentColor(),
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        Spacer(Modifier.width(11.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                item.title.ifBlank { "新消息" },
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                item.body,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }

    if (showGuide) {
        ReceiverGuideSheet { showGuide = false }
    }

    if (showBackgroundGuide) {
        BackgroundGuideSheet(
            onDismiss = { showBackgroundGuide = false },
            onPermissionChanged = { guideRefreshTick++ }
        )
    }

    detail?.let { item ->
        MessageDetailSheet(
            type = EventType.fromWire(item.type),
            title = item.title,
            body = item.body,
            code = item.code,
            timeMillis = item.receivedAt,
            imagePath = item.imagePath,
            imageAnimated = item.imageAnimated,
            replyId = item.replyId,
            onDismiss = { detail = null }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReceiverGuideSheet(onDismiss: () -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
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
            Text(
                "怎么搭接收端",
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.revealOnEnter(0)
            )
            Spacer(Modifier.height(14.dp))
            Box(Modifier.revealOnEnter(1)) {
                GuideStepRow(
                    1,
                    GuideStep("另一台手机装 AirBridge，在「通道」里启用 ntfy，填好服务器和主题。")
                )
            }
            Box(Modifier.revealOnEnter(2)) {
                GuideStepRow(
                    2,
                    GuideStep("这里填一模一样的服务器和主题，打开接收模式。")
                )
            }
            Box(Modifier.revealOnEnter(3)) {
                GuideStepRow(
                    3,
                    GuideStep("接收端也要放行后台：按下面的本机品牌步骤设置自启动、关闭省电和睡眠待机，并允许后台高耗电，在最近任务里锁定（不要隐藏后台）。")
                )
            }
            Spacer(Modifier.height(12.dp))
            Box(Modifier.revealOnEnter(4)) {
                VendorKeepAliveCard()
            }
            Spacer(Modifier.height(12.dp))
            Box(Modifier.revealOnEnter(5)) {
                TipRow("如果只闪状态栏小图标不弹横幅：打开系统通知设置，允许横幅 / 悬浮通知、锁屏通知和响铃或震动，并把「接收消息」类别设为重要。")
            }
            Spacer(Modifier.height(8.dp))
            Box(Modifier.revealOnEnter(6)) {
                TipRow("主题名等于密码。起一个别人猜不到的名字，否则别人订阅同一个主题也能收到你的短信。")
            }
        }
    }
}

@Composable
private fun ReceivedTile(
    item: ReceivedEntity,
    copied: Boolean,
    onOpen: () -> Unit,
    onCopy: (String) -> Unit
) {
    val type = EventType.fromWire(item.type)
    val call = remember(type, item.body) {
        if (type == EventType.CALL || type == EventType.MISSED_CALL) parseCallPresentation(item.body) else null
    }
    val tint = if (type == EventType.MISSED_CALL) SystemRed else accentColor()
    GlassTile(onClick = onOpen) {
        Box(
            Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(13.dp))
                .background(tint.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                typeIcon(type),
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(20.dp)
            )
        }
        Spacer(Modifier.width(13.dp))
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
                    Spacer(Modifier.height(3.dp))
                    Text(
                        meta,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            } else {
                val imagePath = item.imagePath?.takeIf { it.isNotBlank() && File(it).exists() }
                val hidePlaceholder = imagePath != null && item.body.trim() == "[图片]"
                if (!hidePlaceholder) {
                    Spacer(Modifier.height(3.dp))
                    Text(
                        item.body,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        localize = false
                    )
                }
            }
            val imagePath = item.imagePath?.takeIf { it.isNotBlank() && File(it).exists() }
            if (call == null && imagePath != null) {
                Spacer(Modifier.height(8.dp))
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(132.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(fillColor())
                ) {
                    EventImageView(
                        path = imagePath,
                        modifier = Modifier.matchParentSize(),
                        animateGif = false,
                        contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                        decodeMaxDim = 480
                    )
                    if (item.imageAnimated) {
                        Text(
                            "GIF",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(6.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(Color.Black.copy(alpha = 0.55f))
                                .padding(horizontal = 5.dp, vertical = 2.dp)
                        )
                    }
                }
            }
            item.code?.let { code ->
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (copied) "已复制 $code" else "验证码 $code",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (copied) SystemGreen else MaterialTheme.colorScheme.primary
                    )
                    Spacer(Modifier.width(8.dp))
                    Icon(
                        Icons.Rounded.ContentCopy,
                        contentDescription = "复制验证码",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .size(16.dp)
                            .bounceClick { onCopy(code) }
                    )
                }
            }
        }
    }
}

private fun statusTitle(config: ReceiverConfig, state: NtfyReceiver.State): String = when {
    !config.enabled -> "未开启"
    config.topic.isBlank() -> "还差主题"
    state is NtfyReceiver.State.Connected -> "正在接收"
    state is NtfyReceiver.State.Connecting -> "连接中"
    state is NtfyReceiver.State.Failed -> "连接断开"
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
    EventType.TEXT -> Icons.AutoMirrored.Rounded.Send
    EventType.TEST -> Icons.Rounded.Bolt
    EventType.NOTIFICATION -> Icons.Rounded.Notifications
}

private fun formatTime(timestamp: Long): String =
    SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(Date(timestamp))

package com.airbridge.relay.ui

import android.Manifest
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Inbox
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.PhoneIphone
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.airbridge.relay.core.AppGraph
import com.airbridge.relay.i18n.AppLanguage
import com.airbridge.relay.service.RelayService
import com.airbridge.relay.core.Relay
import com.airbridge.relay.data.CallForwardConfig
import com.airbridge.relay.data.ChannelConfig
import com.airbridge.relay.send.BarkSender
import com.airbridge.relay.send.GuideStep
import com.airbridge.relay.send.NtfySender
import com.airbridge.relay.send.NtfyTopic
import com.airbridge.relay.send.SendResult
import com.airbridge.relay.send.SenderRegistry
import com.airbridge.relay.telephony.CallForwardingManager
import com.airbridge.relay.util.DeviceOem
import com.airbridge.relay.util.Perms
import com.airbridge.relay.util.Recents
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/* ---------- 状态模型 ---------- */

/** 这台手机在首次引导里选定的角色；之后只能从设置「重走引导」重新选择。 */
private enum class DeviceRole { SENDER, RECEIVER }

/** 发送端在引导里选择的接收端平台：决定推送通道和呼叫转移展示哪一套步骤，步骤数不变。 */
private enum class ReceiverPlatform { IPHONE, ANDROID }

enum class SetupStep(val title: String) {
    WELCOME("欢迎"),
    PERMISSIONS("基础权限"),
    NOTIFICATION_ACCESS("通知使用权"),
    BACKGROUND("后台放行"),
    CHANNEL("推送通道"),
    CALL_FORWARD("呼叫转移"),
    DONE("完成")
}

data class SetupState(
    val sms: Boolean,
    val phone: Boolean,
    val callLog: Boolean,
    val callPhone: Boolean,
    val postNotifications: Boolean,
    val notificationListener: Boolean,
    val battery: Boolean,
    val channelReady: Boolean,
    val callForwardReady: Boolean
) {
    fun done(step: SetupStep): Boolean = when (step) {
        SetupStep.WELCOME, SetupStep.DONE -> true
        SetupStep.PERMISSIONS -> sms && phone && callLog && callPhone && postNotifications
        SetupStep.NOTIFICATION_ACCESS -> notificationListener
        SetupStep.BACKGROUND -> battery
        SetupStep.CHANNEL -> channelReady
        SetupStep.CALL_FORWARD -> callForwardReady
    }

    /** 第一个还没做完的步骤；全部做完返回 null。 */
    fun nextPending(): SetupStep? = SetupStep.entries.firstOrNull {
        it != SetupStep.WELCOME && it != SetupStep.DONE && !done(it)
    }
}

val ALL_PERMISSIONS = arrayOf(
    Manifest.permission.RECEIVE_SMS,
    Manifest.permission.READ_PHONE_STATE,
    Manifest.permission.READ_CALL_LOG,
    Manifest.permission.CALL_PHONE,
    Manifest.permission.POST_NOTIFICATIONS
)

private fun setupStateFrom(snapshot: Perms.Snapshot): SetupState = SetupState(
    sms = snapshot.sms,
    phone = snapshot.phone,
    callLog = snapshot.callLog,
    callPhone = snapshot.callPhone,
    postNotifications = snapshot.postNotifications,
    notificationListener = snapshot.notificationListener,
    battery = snapshot.ignoreBatteryOptimizations,
    channelReady = SenderRegistry.enabled(AppGraph.settings).isNotEmpty(),
    callForwardReady = AppGraph.settings.callForward.targetNumber.isNotBlank()
)

@Composable
fun rememberSetupState(revision: Long, extraTick: Int = 0): SetupState {
    val context = LocalContext.current
    return remember(revision, extraTick) { setupStateFrom(Perms.snapshot(context)) }
}

/** 状态页已经取过权限快照时直接复用，避免同一次显示里重复查询系统权限。 */
@Composable
fun rememberSetupState(snapshot: Perms.Snapshot, revision: Long): SetupState =
    remember(snapshot, revision) { setupStateFrom(snapshot) }

/* ---------- 引导页 ---------- */

@Composable
fun GuideScreen(onFinish: () -> Unit) {
    val context = LocalContext.current
    val revision = AppGraph.settings.revision.collectAsStateWithLifecycle().value
    val resumeTick = rememberResumeTick()
    var permissionTick by remember { mutableIntStateOf(0) }
    val state = rememberSetupState(revision, resumeTick + permissionTick)

    val steps = SetupStep.entries
    var step by rememberSaveable { mutableStateOf(SetupStep.WELCOME) }
    var role by rememberSaveable { mutableStateOf<DeviceRole?>(null) }
    var receiverPlatform by rememberSaveable {
        mutableStateOf(
            when (AppGraph.settings.receiverPlatform) {
                "android" -> ReceiverPlatform.ANDROID
                "iphone" -> ReceiverPlatform.IPHONE
                else -> null
            }
        )
    }
    // 接收端在进入主界面之前先看一页发送端 ntfy 的简短说明
    var receiverIntro by rememberSaveable { mutableStateOf(false) }
    var showLanguage by rememberSaveable { mutableStateOf(false) }
    val language = AppLanguage.current
    val index = steps.indexOf(step)

    // 通道测试失败时不让"下一步"变成主按钮，避免测试没通过就糊里糊涂往下走
    var channelTestOk by rememberSaveable { mutableStateOf<Boolean?>(null) }

    // 权限弹窗的按钮在屏幕底部，和向导底部按钮几乎重合。连点"允许"时，
    // 弹窗切换的空隙里点击会落到我们的按钮上，所以这段时间一律不响应。
    var permissionInFlight by remember { mutableStateOf(false) }
    var guardUntil by remember { mutableLongStateOf(0L) }

    // 每次前进后按钮冷却一小段时间并置灰：防止连点一口气走完，
    // 也让用户看得出现在还不能点。
    var cooling by remember { mutableStateOf(false) }
    LaunchedEffect(cooling) {
        if (cooling) {
            delay(ADVANCE_COOLDOWN_MILLIS)
            cooling = false
        }
    }

    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        permissionTick++
        permissionInFlight = false
        guardUntil = System.currentTimeMillis() + PERMISSION_COOLDOWN_MILLIS
    }

    fun requestPermissions() {
        if (permissionInFlight || System.currentTimeMillis() < guardUntil) return
        permissionInFlight = true
        launcher.launch(ALL_PERMISSIONS)
    }

    fun finishAsReceiver() {
        // 接收端：保存角色，跳过发送端步骤，直接进入消息页
        AppGraph.settings.setReceiverRole(true)
        AppGraph.settings.updateReceiver { it.copy(enabled = true) }
        AppGraph.settings.setListening(true)
        runCatching { RelayService.start(context) }
        onFinish()
    }

    fun advance() {
        if (permissionInFlight || cooling || System.currentTimeMillis() < guardUntil) return
        if (receiverIntro) {
            if (cooling) return
            guardUntil = System.currentTimeMillis() + ADVANCE_COOLDOWN_MILLIS
            cooling = true
            finishAsReceiver()
            return
        }
        if (step == SetupStep.WELCOME) {
            when (role) {
                null -> return
                DeviceRole.RECEIVER -> {
                    guardUntil = System.currentTimeMillis() + ADVANCE_COOLDOWN_MILLIS
                    cooling = true
                    receiverIntro = true
                    return
                }
                DeviceRole.SENDER -> {
                    val platform = receiverPlatform ?: return
                    // 从接收端重走引导切回发送端
                    AppGraph.settings.setReceiverRole(false)
                    AppGraph.settings.updateReceiver { it.copy(enabled = false) }
                    AppGraph.settings.setReceiverPlatform(
                        if (platform == ReceiverPlatform.ANDROID) "android" else "iphone"
                    )
                    AppGraph.settings.setListening(true)
                    runCatching { RelayService.start(context) }
                }
            }
        }
        guardUntil = System.currentTimeMillis() + ADVANCE_COOLDOWN_MILLIS
        cooling = true
        // 用调用时的当前步骤算下一步，不依赖组合时算出来的序号
        val nextIndex = steps.indexOf(step) + 1
        if (nextIndex < steps.size) step = steps[nextIndex] else onFinish()
    }

    GlassScaffold { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .imePadding()
                .padding(horizontal = 20.dp)
        ) {
            GuideHeader(
                index = if (receiverIntro) 1 else index,
                total = if (receiverIntro) 2 else steps.size,
                title = if (receiverIntro) "接收端准备" else step.title,
                language = language,
                onLanguage = { showLanguage = true },
                onBack = {
                    if (receiverIntro) {
                        receiverIntro = false
                        return@GuideHeader
                    }
                    val current = steps.indexOf(step)
                    if (current > 0) step = steps[current - 1]
                }
            )

            if (receiverIntro) {
                Column(
                    Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    ReceiverIntroStep()
                    Spacer(Modifier.height(8.dp))
                }
            } else {
                AnimatedContent(
                    targetState = step,
                    transitionSpec = {
                        (fadeIn(tween(150)) + slideInHorizontally(tween(200)) { it / 8 }) togetherWith
                            (fadeOut(tween(100)) + slideOutHorizontally(tween(140)) { -it / 8 })
                    },
                    modifier = Modifier.weight(1f),
                    label = "step"
                ) { current ->
                    Column(
                        Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        when (current) {
                            SetupStep.WELCOME -> WelcomeStep(
                                role = role,
                                onSelect = { role = it },
                                receiverPlatform = receiverPlatform,
                                onSelectPlatform = { receiverPlatform = it }
                            )
                            SetupStep.PERMISSIONS -> PermissionsStep(state, permissionInFlight, ::requestPermissions)
                            SetupStep.NOTIFICATION_ACCESS -> NotificationAccessStep(state)
                            SetupStep.BACKGROUND -> BackgroundStep(
                                state,
                                hideFromRecents = AppGraph.settings.hideFromRecents,
                                onToggleHideFromRecents = { on ->
                                    AppGraph.settings.setHideFromRecents(on)
                                    Recents.apply(context, on)
                                }
                            )
                            SetupStep.CHANNEL -> ChannelStep(
                                receiverPlatform = receiverPlatform,
                                onTestResult = { channelTestOk = it }
                            )
                            SetupStep.CALL_FORWARD -> CallForwardStep(receiverPlatform)
                            SetupStep.DONE -> DoneStep(state)
                        }
                        Spacer(Modifier.height(8.dp))
                    }
                }
            }

            if (receiverIntro) {
                Column(Modifier.fillMaxWidth().padding(vertical = 14.dp)) {
                    GlassButton(
                        text = "知道了，进入接收端",
                        onClick = ::advance,
                        modifier = Modifier.fillMaxWidth(),
                        scaleOnPress = false,
                        triggerOnPress = true,
                        icon = Icons.Rounded.Check
                    )
                }
            } else {
                GuideFooter(
                    step = step,
                    role = role,
                    receiverPlatform = receiverPlatform,
                    done = state.done(step) && !(step == SetupStep.CHANNEL && channelTestOk == false),
                    // 冷却交给 advance() 内部拦截，按钮样式不要跟着变灰，否则每一步刚进来都像不可点
                    enabled = !permissionInFlight,
                    onNext = ::advance
                )
            }
        }
    }

    if (showLanguage) {
        LanguageSheet(
            current = language,
            onSelect = { code ->
                AppGraph.settings.updateLanguage(code)
                AppLanguage.set(context, code)
                showLanguage = false
            },
            onDismiss = { showLanguage = false }
        )
    }
}

/** 选了接收端后的简短引导：提醒发送端安卓也要选 ntfy 并填同一套服务器和主题。 */
@Composable
private fun ReceiverIntroStep() {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.height(8.dp))
        Box(
            Modifier
                .size(92.dp)
                .clip(RoundedCornerShape(28.dp))
                .background(
                    Brush.verticalGradient(
                        listOf(
                            accentColor().copy(alpha = 0.22f),
                            accentColor().copy(alpha = 0.08f)
                        )
                    )
                )
                .border(1.dp, Color.White.copy(alpha = 0.35f), RoundedCornerShape(28.dp)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.Rounded.Inbox,
                contentDescription = null,
                tint = accentColor(),
                modifier = Modifier.size(40.dp)
            )
        }
        Spacer(Modifier.height(16.dp))
        Text(
            "还需要在发送端选择 ntfy",
            style = MaterialTheme.typography.headlineSmall,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(8.dp))
        Text(
            "这台手机作为接收端后，另一台安卓需要开启 ntfy 通道，两端填同一个服务器和主题才能收到消息。",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(20.dp))
        GlassCard(padding = PaddingValues(horizontal = 16.dp, vertical = 10.dp)) {
            GuideStepRow(
                1,
                GuideStep("在另一台安卓上打开 AirBridge，首次引导里选择「发送端」。")
            )
            Spacer(Modifier.height(10.dp))
            Hairline()
            Spacer(Modifier.height(10.dp))
            GuideStepRow(
                2,
                GuideStep("发送端进入「通道」→ 启用 ntfy，记下服务器地址和主题（主题相当于密码，起个猜不到的）。")
            )
            Spacer(Modifier.height(10.dp))
            Hairline()
            Spacer(Modifier.height(10.dp))
            GuideStepRow(
                3,
                GuideStep("回到这台手机，在「接收」页填一样的服务器和主题，打开接收模式。")
            )
        }
        Spacer(Modifier.height(12.dp))
        GlassCard(padding = PaddingValues(horizontal = 16.dp, vertical = 14.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Icon(
                    Icons.Rounded.Info,
                    contentDescription = null,
                    tint = mutedTextColor(),
                    modifier = Modifier.size(19.dp).padding(top = 1.dp)
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    "也别忘了给接收端做后台放行：允许自启动、电池优化设为「无限制」，并在设置里打开「隐藏后台」。之后在接收页点「怎么搭」还能再看。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun GuideHeader(
    index: Int,
    total: Int,
    title: String,
    language: String,
    onLanguage: () -> Unit,
    onBack: () -> Unit
) {
    Column(Modifier.padding(top = 8.dp, bottom = 14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (index > 0) {
                Box(
                    Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(fillColor())
                        .bounceClick(onClick = onBack),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "上一步",
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(19.dp)
                    )
                }
                Spacer(Modifier.width(12.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(
                    "第 ${index + 1} 步 / 共 $total 步",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    title,
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.width(8.dp))
            // 首次打开就能换语言，不用先走完引导进设置
            Row(
                Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(fillColor())
                    .bounceClick(onClick = onLanguage)
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Rounded.Language,
                    contentDescription = "切换语言",
                    tint = accentColor(),
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(5.dp))
                Text(
                    AppLanguage.displayName(language),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    localize = false
                )
            }
        }

        Spacer(Modifier.height(14.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            repeat(total) { i ->
                val progress by animateFloatAsState(
                    targetValue = if (i <= index) 1f else 0f,
                    animationSpec = tween(180),
                    label = "segment"
                )
                Box(
                    Modifier
                        .weight(1f)
                        .height(3.dp)
                        .clip(CircleShape)
                        .background(fillColor())
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth(progress)
                            .height(3.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary)
                    )
                }
            }
        }
    }
}

@Composable
private fun GuideFooter(
    step: SetupStep,
    role: DeviceRole?,
    receiverPlatform: ReceiverPlatform?,
    done: Boolean,
    enabled: Boolean,
    onNext: () -> Unit
) {
    val ready = role != null && (role != DeviceRole.SENDER || receiverPlatform != null)
    Column(Modifier.fillMaxWidth().padding(vertical = 14.dp)) {
        when {
            step == SetupStep.WELCOME -> GlassButton(
                text = when {
                    role == null -> "请先选择角色"
                    role == DeviceRole.RECEIVER -> "以接收端进入"
                    receiverPlatform == null -> "请先选择接收端"
                    else -> "开始设置"
                },
                onClick = onNext,
                modifier = Modifier.fillMaxWidth(),
                enabled = enabled && ready,
                scaleOnPress = false,
                triggerOnPress = true,
                icon = if (role == DeviceRole.RECEIVER) Icons.Rounded.Inbox else Icons.Rounded.AutoAwesome
            )

            step == SetupStep.DONE -> GlassButton(
                text = "进入应用",
                onClick = onNext,
                modifier = Modifier.fillMaxWidth(),
                enabled = enabled,
                scaleOnPress = false,
                triggerOnPress = true,
                icon = Icons.Rounded.Check
            )

            // 呼叫转移是可选项：不管开没开通，底部都保持蓝色「下一步」，避免看起来像不可点的灰按钮
            step == SetupStep.CALL_FORWARD -> {
                GlassButton(
                    text = "下一步",
                    onClick = onNext,
                    modifier = Modifier.fillMaxWidth(),
                    enabled = enabled,
                    scaleOnPress = false,
                    triggerOnPress = true,
                    icon = Icons.AutoMirrored.Rounded.ArrowForward
                )
                if (!done) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "呼叫转移可以之后再开，不设置也能直接进入下一步。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.fillMaxWidth(),
                        textAlign = TextAlign.Center
                    )
                }
            }

            done -> GlassButton(
                text = "下一步",
                onClick = onNext,
                modifier = Modifier.fillMaxWidth(),
                enabled = enabled,
                scaleOnPress = false,
                triggerOnPress = true,
                icon = Icons.AutoMirrored.Rounded.ArrowForward
            )

            else -> {
                GlassButton(
                    text = "跳过，稍后再说",
                    onClick = onNext,
                    modifier = Modifier.fillMaxWidth(),
                    enabled = enabled,
                    scaleOnPress = false,
                    triggerOnPress = true,
                    primary = false
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    "这一项还没完成，可以先进应用，之后在「状态」页继续。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

/* ---------- 各步内容 ---------- */

@Composable
private fun WelcomeStep(
    role: DeviceRole?,
    onSelect: (DeviceRole) -> Unit,
    receiverPlatform: ReceiverPlatform?,
    onSelectPlatform: (ReceiverPlatform) -> Unit
) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(contentAlignment = Alignment.Center) {
            Box(
                Modifier
                    .size(168.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.radialGradient(
                            listOf(accentColor().copy(alpha = 0.16f), Color.Transparent)
                        )
                    )
            )
            SignalBeacon(
                active = true,
                tint = accentColor(),
                size = 92.dp
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(
            "选择这台手机的角色",
            style = MaterialTheme.typography.headlineMedium,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(8.dp))
        Text(
            "首次选好后不再在底部显示接收入口；想更换可以在设置里重走引导。",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(22.dp))
        RoleCard(
            icon = Icons.AutoMirrored.Rounded.Send,
            title = "发送端",
            body = "这台手机插着卡，把短信、验证码、通知和来电转发到另一台手机。",
            selected = role == DeviceRole.SENDER,
            onClick = { onSelect(DeviceRole.SENDER) }
        )
        Spacer(Modifier.height(12.dp))
        RoleCard(
            icon = Icons.Rounded.Inbox,
            title = "接收端",
            body = "这台手机专门收消息，订阅发送端的主题并弹提醒，不再转发本机内容。",
            selected = role == DeviceRole.RECEIVER,
            onClick = { onSelect(DeviceRole.RECEIVER) }
        )
        AnimatedVisibility(visible = role == DeviceRole.SENDER) {
            Column(Modifier.fillMaxWidth().padding(top = 18.dp)) {
                Text(
                    "接收端是什么手机？",
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "选好后，后面的推送通道和呼叫转移会按这种手机给对应的步骤。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(10.dp))
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    PlatformCard(
                        icon = Icons.Rounded.PhoneIphone,
                        title = "iPhone",
                        selected = receiverPlatform == ReceiverPlatform.IPHONE,
                        onClick = { onSelectPlatform(ReceiverPlatform.IPHONE) },
                        modifier = Modifier.weight(1f)
                    )
                    PlatformCard(
                        icon = Icons.Rounded.PhoneAndroid,
                        title = "安卓手机",
                        selected = receiverPlatform == ReceiverPlatform.ANDROID,
                        onClick = { onSelectPlatform(ReceiverPlatform.ANDROID) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
        Spacer(Modifier.height(22.dp))
        GlassCard(padding = PaddingValues(horizontal = 16.dp, vertical = 4.dp)) {
            FeatureRow(Icons.Rounded.Sms, "短信与验证码", "收到后立刻转发，验证码自动识别")
            Hairline(start = 33.dp)
            FeatureRow(Icons.Rounded.Notifications, "App 通知", "只挑你关心的 App，噪音不进手机")
            Hairline(start = 33.dp)
            FeatureRow(Icons.Rounded.Call, "来电", "用运营商呼叫转移接听，关机也能转")
        }
    }
}

@Composable
private fun PlatformCard(
    icon: ImageVector,
    title: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = accentColor()
    val dark = isAppDark()
    val shape = RoundedCornerShape(18.dp)
    val borderColor by animateColorAsState(
        targetValue = if (selected) accent.copy(alpha = 0.55f) else Color.White.copy(alpha = if (dark) 0.24f else 0.85f),
        animationSpec = tween(120),
        label = "platformBorder"
    )
    val bg by animateColorAsState(
        targetValue = if (selected) {
            if (dark) Color(0xFF1E2638).copy(alpha = 0.72f) else Color(0xFFF1F5FD).copy(alpha = 0.82f)
        } else {
            if (dark) Color(0xFF1B1B1F).copy(alpha = 0.60f) else Color.White.copy(alpha = 0.66f)
        },
        animationSpec = tween(120),
        label = "platformBg"
    )
    Row(
        modifier = modifier
            .height(58.dp)
            .shadow(
                elevation = if (selected) 12.dp else 8.dp,
                shape = shape,
                clip = false,
                ambientColor = Color.Black.copy(alpha = if (dark) 0.28f else 0.04f),
                spotColor = Color.Black.copy(alpha = if (dark) 0.36f else 0.08f)
            )
            .bounceClick(onClick = onClick)
            .clip(shape)
            .background(bg)
            .border(1.dp, borderColor, shape)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(if (selected) accent.copy(alpha = if (dark) 0.30f else 0.16f) else fillColor()),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = if (selected) accent else mutedTextColor(),
                modifier = Modifier.size(18.dp)
            )
        }
        Spacer(Modifier.width(10.dp))
        Text(
            title,
            style = MaterialTheme.typography.titleSmall,
            color = if (selected) accent else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
            maxLines = 1
        )
        if (selected) {
            Icon(
                Icons.Rounded.Check,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun RoleCard(
    icon: ImageVector,
    title: String,
    body: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val accent = accentColor()
    val dark = isAppDark()
    val shape = RoundedCornerShape(22.dp)
    val borderColor by animateColorAsState(
        targetValue = if (selected) accent.copy(alpha = 0.55f) else Color.White.copy(alpha = if (dark) 0.24f else 0.85f),
        animationSpec = tween(120),
        label = "roleBorder"
    )
    val bg by animateColorAsState(
        targetValue = if (selected) {
            if (dark) Color(0xFF1E2638).copy(alpha = 0.72f) else Color(0xFFF1F5FD).copy(alpha = 0.82f)
        } else {
            if (dark) Color(0xFF1B1B1F).copy(alpha = 0.60f) else Color.White.copy(alpha = 0.66f)
        },
        animationSpec = tween(120),
        label = "roleBg"
    )
    val iconBg by animateColorAsState(
        targetValue = if (selected) accent.copy(alpha = if (dark) 0.30f else 0.16f) else fillColor(),
        animationSpec = tween(120),
        label = "roleIconBg"
    )
    val iconTint by animateColorAsState(
        targetValue = if (selected) accent else mutedTextColor(),
        animationSpec = tween(120),
        label = "roleIconTint"
    )
    val checkScale by animateFloatAsState(
        targetValue = if (selected) 1f else 0.82f,
        animationSpec = spring(dampingRatio = 0.8f, stiffness = 900f),
        label = "roleCheckScale"
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(
                elevation = 12.dp,
                shape = shape,
                clip = false,
                ambientColor = Color.Black.copy(alpha = if (dark) 0.28f else 0.04f),
                spotColor = Color.Black.copy(alpha = if (dark) 0.36f else 0.08f)
            )
            .bounceClick(onClick = onClick)
            .clip(shape)
            .background(bg)
            .background(
                Brush.verticalGradient(
                    0f to Color.White.copy(alpha = if (dark) 0.12f else 0.46f),
                    0.46f to Color.Transparent,
                    1f to Color.White.copy(alpha = if (dark) 0.02f else 0.08f)
                )
            )
            .border(if (selected) 1.2.dp else 1.dp, borderColor, shape)
            .padding(horizontal = 16.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .size(46.dp)
                .clip(RoundedCornerShape(15.dp))
                .background(iconBg)
                .border(1.dp, Color.White.copy(alpha = if (dark) 0.12f else 0.55f), RoundedCornerShape(15.dp)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(22.dp)
            )
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(3.dp))
            Text(
                body,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(Modifier.width(10.dp))
        Box(
            Modifier
                .size(24.dp)
                .scale(checkScale)
                .clip(CircleShape)
                .background(if (selected) accent.copy(alpha = 0.92f) else fillColor()),
            contentAlignment = Alignment.Center
        ) {
            if (selected) {
                Icon(
                    Icons.Rounded.Check,
                    contentDescription = "已选择",
                    tint = Color.White,
                    modifier = Modifier.size(15.dp)
                )
            }
        }
    }
}

@Composable
private fun FeatureRow(icon: ImageVector, title: String, body: String) {
    SurfaceRow {
        Icon(
            icon,
            contentDescription = null,
            tint = accentColor(),
            modifier = Modifier.size(20.dp)
        )
        Spacer(Modifier.width(13.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(
                body,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun PermissionsStep(
    state: SetupState,
    busy: Boolean,
    onRequest: () -> Unit
) {
    GlassCard {
        Text("先给 5 个权限", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(6.dp))
        Text(
            "这些权限只用来读短信、识别来电和设置呼叫转移，数据不会上传到任何地方。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(14.dp))
        PermRow("短信", "接收短信", state.sms)
        PermRow("电话状态", "知道有电话打进来", state.phone)
        PermRow("通话记录", "识别来电号码与时间", state.callLog)
        PermRow("拨打电话", "设置呼叫转移", state.callPhone)
        PermRow("通知", "显示常驻通知", state.postNotifications)
        Spacer(Modifier.height(14.dp))
        GlassButton(
            text = if (busy) "正在等待系统授权…" else "一键授予",
            onClick = onRequest,
            modifier = Modifier.fillMaxWidth(),
            enabled = !busy,
            icon = Icons.Rounded.Shield
        )
    }
}

@Composable
private fun PermRow(title: String, description: String, granted: Boolean) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        StatusDot(if (granted) SystemGreen else SystemOrange)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(
                description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Text(
            if (granted) "已授予" else "未授予",
            style = MaterialTheme.typography.labelMedium,
            color = if (granted) SystemGreen else SystemOrange
        )
    }
}

@Composable
private fun NotificationAccessStep(state: SetupState) {
    val context = LocalContext.current
    GlassCard {
        Text("打开通知使用权", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(6.dp))
        Text(
            "有了它，这台手机才能读到其他 App 的通知。它同时是来电号码的备用来源，" +
                "系统电话应用不给号码时靠它补上。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(16.dp))
        GlassButton(
            text = "去系统设置开启",
            onClick = { Perms.openNotificationListenerSettings(context) },
            modifier = Modifier.fillMaxWidth(),
            icon = Icons.Rounded.OpenInNew
        )
        Spacer(Modifier.height(12.dp))
        StatusLine(state.notificationListener, "已经开启", "还没开启，从设置里回来后会刷新")
    }
}

@Composable
private fun BackgroundStep(
    state: SetupState,
    hideFromRecents: Boolean,
    onToggleHideFromRecents: (Boolean) -> Unit
) {
    if (DeviceOem.isHuaweiLike) {
        HarmonyBackgroundGuide(
            batteryOk = state.battery,
            hideFromRecents = hideFromRecents,
            onToggleHideFromRecents = onToggleHideFromRecents
        )
        return
    }
    val context = LocalContext.current
    var showVendors by rememberSaveable { mutableStateOf(false) }
    GlassCard {
        Text("别让系统杀掉它", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(6.dp))
        Text(
            "国产系统会在锁屏后清理后台。这几项不放行，转发就会中断，这是整个方案最脆弱的一环。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
    Spacer(Modifier.height(12.dp))
    GlassCard(padding = PaddingValues(horizontal = 16.dp, vertical = 4.dp)) {
        ActionRow(
            icon = Icons.Rounded.BatteryChargingFull,
            title = "忽略电池优化",
            description = "允许后台持续运行",
            done = state.battery,
            onClick = { Perms.requestIgnoreBatteryOptimizations(context) }
        )
        Hairline(start = 33.dp)
        ActionRow(
            icon = Icons.Rounded.Shield,
            title = "自启动 / 启动管理",
            description = "重启后自动恢复",
            done = null,
            onClick = { Perms.openAutoStart(context) }
        )
        Hairline(start = 33.dp)
        ActionRow(
            icon = Icons.Rounded.Tune,
            title = "厂商省电策略",
            description = "各家系统自己的后台限制",
            done = null,
            onClick = { Perms.openAppDetails(context) }
        )
        Hairline(start = 33.dp)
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
                    "不出现在最近任务列表，一键清理时不误删",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            GlassSwitch(checked = hideFromRecents, onCheckedChange = onToggleHideFromRecents)
        }
        Hairline(start = 33.dp)
        VendorGuideRow(expanded = showVendors) { showVendors = !showVendors }
        AnimatedVisibility(
            visible = showVendors,
            enter = expandVertically(tween(160)) + fadeIn(tween(120)),
            exit = shrinkVertically(tween(130)) + fadeOut(tween(90))
        ) {
            VendorGuideList()
        }
    }
}

/** 折叠开关：默认收起，展开后列出各厂商的省电设置路径。 */
@Composable
private fun VendorGuideRow(expanded: Boolean, onToggle: () -> Unit) {
    val rotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = tween(120),
        label = "vendorChevron"
    )
    SurfaceRow(onClick = onToggle) {
        Text(
            if (expanded) "收起各厂商省电设置" else "查看各厂商省电设置",
            style = MaterialTheme.typography.bodyMedium,
            color = accentColor(),
            modifier = Modifier.weight(1f)
        )
        Icon(
            Icons.Rounded.ExpandMore,
            contentDescription = if (expanded) "收起" else "展开",
            tint = accentColor(),
            modifier = Modifier
                .size(20.dp)
                .rotate(rotation)
        )
    }
}

@Composable
private fun VendorGuideList() {
    Column(Modifier.padding(start = 2.dp, end = 2.dp, top = 2.dp, bottom = 16.dp)) {
        VENDOR_GUIDE.forEachIndexed { index, (vendor, steps) ->
            if (index > 0) Spacer(Modifier.height(12.dp))
            Text(
                vendor,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.height(2.dp))
            Text(
                steps,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

private val VENDOR_GUIDE: List<Pair<String, String>> = listOf(
    "小米 / 红米" to
        "设置 → 应用设置 → 应用管理 → AirBridge → 省电策略 → 无限制；打开自启动，并在设置里打开「隐藏后台」（或最近任务里下拉加锁）。",
    "华为 / 荣耀" to
        "设置 → 应用和服务 → 应用启动管理 → AirBridge → 关闭自动管理，打开允许自启动、允许关联启动和允许后台活动；设置 → 电池 → 更多电池设置 → 打开休眠时始终保持网络连接；关掉省电模式，并在最近任务里下拉锁定 AirBridge。",
    "OPPO / 一加 / realme" to
        "设置 → 应用 → 应用管理 → AirBridge → 耗电管理 → 允许完全后台行为，并关掉智能省电限制。",
    "vivo / iQOO" to
        "设置 → 应用与权限 → 应用管理 → AirBridge → 电池 → 允许后台高耗电；i 管家 → 应用管理 → 自启动 → 允许。",
    "三星" to
        "设置 → 应用 → AirBridge → 电池 → 不受限；设置 → 电池 → 后台使用限制，把 AirBridge 加进「从不自动休眠的应用」。",
    "魅族" to
        "手机管家 → 权限管理 → 后台管理 → AirBridge → 允许后台运行。",
    "原生 Android / Pixel" to
        "设置 → 应用 → AirBridge → 电池 → 不受限制。"
)

@Composable
private fun ActionRow(
    icon: ImageVector,
    title: String,
    description: String,
    done: Boolean?,
    onClick: () -> Unit
) {
    SurfaceRow(onClick = onClick) {
        Icon(icon, contentDescription = null, tint = accentColor(), modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(13.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(
                description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (done == true) {
            Text("已完成", style = MaterialTheme.typography.labelMedium, color = SystemGreen)
        } else {
            Text("去设置", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable
private fun ChannelStep(receiverPlatform: ReceiverPlatform?, onTestResult: (Boolean?) -> Unit) {
    // 接收端是安卓时直接用 AirBridge 自带的 ntfy 接收，不再引导去 App Store 装 Bark
    if (receiverPlatform == ReceiverPlatform.ANDROID) {
        NtfyChannelStep(onTestResult)
    } else {
        BarkChannelStep(onTestResult)
    }
}

@Composable
private fun BarkChannelStep(onTestResult: (Boolean?) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val initial = remember { AppGraph.settings.channel("bark") }

    var key by rememberSaveable { mutableStateOf(initial.params["device_key"].orEmpty()) }
    var server by rememberSaveable { mutableStateOf(initial.params["server"].orEmpty()) }
    var busy by remember { mutableStateOf(false) }
    var resultOk by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var extracted by remember { mutableStateOf(false) }
    val barkGuide = remember { BarkSender().guide().take(3) }

    GlassCard {
        Text("先配一个推送通道", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(6.dp))
        Text(
            "推荐 Bark，三步就能配好：",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(8.dp))
        barkGuide.forEachIndexed { index, step -> GuideStepRow(index + 1, step) }
        Spacer(Modifier.height(12.dp))
        GlassTextField(
            value = key,
            onValueChange = {
                // 输入过程中一律不动，保存或测试时才清洗，避免逐字输入到一半被拆掉
                key = it
                extracted = false
                message = null
                onTestResult(null)
            },
            label = "Device Key",
            hint = "Bark 首页那串字符",
            secret = true
        )
        Row(
            Modifier.fillMaxWidth().padding(top = 8.dp),
            horizontalArrangement = Arrangement.End
        ) {
            Text(
                "从剪贴板粘贴",
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .bounceClick {
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        val text = runCatching {
                            clipboard?.primaryClip?.takeIf { it.itemCount > 0 }
                                ?.getItemAt(0)?.coerceToText(context)?.toString()?.trim().orEmpty()
                        }.getOrDefault("")
                        if (text.isBlank()) {
                            resultOk = false
                            message = "剪贴板里没有内容，先在 Bark 里复制首页那串字符"
                        } else {
                            key = text
                            extracted = false
                            message = null
                            onTestResult(null)
                        }
                    }
                    .padding(vertical = 4.dp, horizontal = 2.dp)
            )
        }
        if (extracted) {
            Spacer(Modifier.height(6.dp))
            Text(
                "已从粘贴的推送地址里取出 Device Key",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary
            )
        }
        Spacer(Modifier.height(10.dp))
        GlassTextField(
            value = server,
            onValueChange = {
                server = it
                message = null
                onTestResult(null)
            },
            label = "服务器地址（可选）",
            hint = "默认 https://api.day.app"
        )
        Spacer(Modifier.height(14.dp))
        GlassButton(
            text = if (busy) "发送中…" else "保存并测试",
            onClick = {
                // 粘贴整条推送地址时，只取中间的 Key，并回填到输入框
                val deviceKey = BarkSender.extractKey(key)
                if (deviceKey.isBlank()) {
                    resultOk = false
                    message = "先把 Bark 首页那串字符粘贴到上面的 Device Key"
                } else {
                    extracted = deviceKey != key.trim()
                    key = deviceKey
                    val params = buildMap {
                        put("device_key", deviceKey)
                        if (server.isNotBlank()) put("server", server.trim())
                    }
                    val config = ChannelConfig("bark", enabled = true, params = params)
                    AppGraph.settings.updateChannel(config)
                    busy = true
                    message = null
                    scope.launch {
                        val result = runCatching { BarkSender().send(context, testEvent(), config) }
                            .getOrElse { SendResult.Err(it.message ?: "发送失败") }
                        busy = false
                        resultOk = result is SendResult.Ok
                        onTestResult(resultOk)
                        message = when (result) {
                            is SendResult.Ok -> "发送成功，去 iPhone 上看看。"
                            is SendResult.Err -> "发送失败：${result.message}"
                        }
                    }
                }
            },
            modifier = Modifier.fillMaxWidth(),
            enabled = !busy,
            icon = Icons.AutoMirrored.Rounded.Send
        )
        message?.let {
            Spacer(Modifier.height(10.dp))
            Text(
                it,
                style = MaterialTheme.typography.bodySmall,
                color = if (resultOk) SystemGreen else MaterialTheme.colorScheme.error
            )
        }
    }

    GlassCard {
        Text("其他通道", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(6.dp))
        Text(
            "飞书、企业微信、钉钉、Telegram、ntfy、邮箱、自定义 Webhook 都可以，进应用后在「通道」页配置。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun NtfyChannelStep(onTestResult: (Boolean?) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val initial = remember { AppGraph.settings.channel("ntfy") }

    var topic by rememberSaveable { mutableStateOf(initial.params["topic"].orEmpty()) }
    var server by rememberSaveable { mutableStateOf(initial.params["server"].orEmpty()) }
    var token by rememberSaveable { mutableStateOf(initial.params["token"].orEmpty()) }
    var busy by remember { mutableStateOf(false) }
    var resultOk by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    val guide = remember {
        listOf(
            GuideStep("在另一台安卓上打开 AirBridge，首次引导里选择「接收端」，不用去 App Store 装别的 App。"),
            GuideStep("接收端在「接收」页填同一个服务器和主题，打开接收模式；发送端就在这里填同一套。"),
            GuideStep("主题名相当于密码，起一个别人猜不到的，比如 my-airbridge-7x9k2。")
        )
    }

    GlassCard {
        Text("先配一个 ntfy 推送通道", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(6.dp))
        Text(
            "接收端是安卓，推荐直接用 AirBridge 自带的接收模式，三步就能配好：",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(8.dp))
        guide.forEachIndexed { index, step -> GuideStepRow(index + 1, step) }
        Spacer(Modifier.height(12.dp))
        GlassTextField(
            value = topic,
            onValueChange = {
                topic = NtfyTopic.filterInput(it)
                message = null
                onTestResult(null)
            },
            label = "Topic",
            hint = "只支持字母、数字、- 和 _，比如 my-airbridge-7x9k2"
        )
        Spacer(Modifier.height(10.dp))
        GlassTextField(
            value = server,
            onValueChange = {
                server = it
                message = null
                onTestResult(null)
            },
            label = "服务器地址（可选）",
            hint = "留空默认填写 https://ntfy.sh"
        )
        Spacer(Modifier.height(10.dp))
        GlassTextField(
            value = token,
            onValueChange = {
                token = it
                message = null
                onTestResult(null)
            },
            label = "Access Token（可选）",
            hint = "私有主题才需要，可留空",
            secret = true
        )
        Spacer(Modifier.height(14.dp))
        GlassButton(
            text = if (busy) "发送中…" else "保存并测试",
            onClick = {
                val cleanTopic = NtfyTopic.normalize(topic)
                if (cleanTopic.isBlank()) {
                    resultOk = false
                    message = "请先填写 Topic"
                    return@GlassButton
                }
                topic = cleanTopic
                val params = buildMap {
                    put("topic", cleanTopic)
                    if (server.isNotBlank()) put("server", server.trim())
                    if (token.isNotBlank()) put("token", token.trim())
                }
                val config = ChannelConfig("ntfy", enabled = true, params = params)
                AppGraph.settings.updateChannel(config)
                busy = true
                message = null
                scope.launch {
                    val result = runCatching { NtfySender().send(context, testEvent(), config) }
                        .getOrElse { SendResult.Err(it.message ?: "发送失败") }
                    busy = false
                    resultOk = result is SendResult.Ok
                    onTestResult(resultOk)
                    message = when (result) {
                        is SendResult.Ok -> "发送成功，去接收端手机上看看。"
                        is SendResult.Err -> "发送失败：${result.message}"
                    }
                }
            },
            modifier = Modifier.fillMaxWidth(),
            enabled = !busy,
            icon = Icons.AutoMirrored.Rounded.Send
        )
        message?.let {
            Spacer(Modifier.height(10.dp))
            Text(
                it,
                style = MaterialTheme.typography.bodySmall,
                color = if (resultOk) SystemGreen else MaterialTheme.colorScheme.error
            )
        }
    }

    GlassCard {
        Text("其他通道", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(6.dp))
        Text(
            "也可以改用 Bark、飞书、企业微信、钉钉、Telegram、邮箱或自定义 Webhook，进应用后在「通道」页配置。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun CallForwardStep(receiverPlatform: ReceiverPlatform?) {
    val context = LocalContext.current
    val initial = remember { AppGraph.settings.callForward }
    val androidReceiver = receiverPlatform == ReceiverPlatform.ANDROID

    var number by remember { mutableStateOf(initial.targetNumber) }
    var mode by remember { mutableStateOf(initial.mode) }
    var message by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }

    GlassCard {
        Text(
            if (androidReceiver) "把电话转给另一台手机" else "把电话转给 iPhone",
            style = MaterialTheme.typography.titleMedium
        )
        Spacer(Modifier.height(6.dp))
        Text(
            "用的是运营商呼叫转移，网络侧完成，这台安卓机关机也能转。转移产生的通话按运营商规则计费。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(14.dp))
        GlassTextField(
            value = number,
            onValueChange = { number = it },
            label = if (androidReceiver) "另一台手机的号码" else "iPhone 的号码",
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone)
        )
        Spacer(Modifier.height(14.dp))
        Text("转移方式", style = MaterialTheme.typography.titleSmall)
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GlassChip(
                text = "无应答（推荐）",
                selected = mode == CallForwardConfig.MODE_NO_ANSWER,
                onClick = { mode = CallForwardConfig.MODE_NO_ANSWER }
            )
            GlassChip(
                text = "无条件",
                selected = mode == CallForwardConfig.MODE_ALWAYS,
                onClick = { mode = CallForwardConfig.MODE_ALWAYS }
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(
            if (mode == CallForwardConfig.MODE_NO_ANSWER) {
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
        Spacer(Modifier.height(14.dp))
        GlassButton(
            text = if (busy) "执行中…" else "开通呼叫转移",
            onClick = {
                val raw = number.trim()
                if (raw.isBlank()) {
                    message = if (androidReceiver) "先填另一台手机的号码" else "先填 iPhone 的号码"
                    return@GlassButton
                }
                val target = CallForwardingManager.normalizeNumber(raw)
                if (target.isEmpty()) {
                    message = "号码格式不正确，只填数字（国际号码可以 + 开头）"
                    return@GlassButton
                }
                AppGraph.settings.updateCallForward { it.copy(targetNumber = target, mode = mode) }
                val mmi = CallForwardingManager.mmi(CallForwardingManager.Action.ACTIVATE, mode, target)
                busy = true
                message = "正在执行 $mmi …"
                CallForwardingManager.execute(context, initial.simSlot, mmi) { outcome ->
                    busy = false
                    message = outcome.message
                    if (!outcome.failed) AppGraph.settings.setCallForwardActive(true)
                    AppGraph.settings.updateCallForward { it.copy(lastMessage = outcome.message) }
                }
            },
            modifier = Modifier.fillMaxWidth(),
            // 号码没填时也保持可点，点击后明确提示先填号码，不再默认灰掉
            enabled = !busy,
            icon = Icons.Rounded.Call
        )
        Spacer(Modifier.height(10.dp))
        GlassButton(
            text = if (busy) "正在关闭…" else "关闭呼叫转移",
            onClick = {
                busy = true
                message = "正在依次关闭无条件 / 无应答 / 遇忙 / 不可及 …"
                CallForwardingManager.cancelAll(context, initial.simSlot) { outcome ->
                    busy = false
                    message = outcome.message
                    if (!outcome.failed) AppGraph.settings.setCallForwardActive(false)
                    AppGraph.settings.updateCallForward { it.copy(lastMessage = outcome.message) }
                }
            },
            modifier = Modifier.fillMaxWidth(),
            enabled = !busy,
            primary = false,
            icon = Icons.Rounded.CallEnd
        )
        message?.let {
            Spacer(Modifier.height(10.dp))
            Text(it, style = MaterialTheme.typography.bodySmall)
        }
        if (DeviceOem.isColorOs) {
            Spacer(Modifier.height(10.dp))
            Text(
                "ColorOS 若提示「连接问题或 MMI 码无效」：可打开拨号 → 右上角「⋮」→ 设置 → 运营商相关设置 → 来电转接 手动设置，并确认已用通话卡、已开通呼叫转移服务。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun DoneStep(state: SetupState) {
    val context = LocalContext.current
    GlassCard {
        Text("设置完成", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(6.dp))
        Text("下面是当前状态。", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(14.dp))
        SummaryRow("短信转发", state.sms)
        SummaryRow("通知转发", state.notificationListener)
        SummaryRow("推送通道", state.channelReady)
        SummaryRow("呼叫转移", state.callForwardReady)
        Spacer(Modifier.height(16.dp))
        GlassButton(
            text = "发一条测试推送",
            onClick = { Relay.submit(context, testEvent()) },
            modifier = Modifier.fillMaxWidth(),
            primary = false,
            icon = Icons.Rounded.Bolt
        )
    }
}

@Composable
private fun SummaryRow(title: String, ok: Boolean) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        StatusDot(if (ok) SystemGreen else SystemOrange)
        Spacer(Modifier.width(12.dp))
        Text(title, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Text(
            if (ok) "已就绪" else "未完成",
            style = MaterialTheme.typography.labelMedium,
            color = if (ok) SystemGreen else SystemOrange
        )
    }
}

@Composable
private fun StatusLine(ok: Boolean, okText: String, pendingText: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        StatusDot(if (ok) SystemGreen else SystemOrange)
        Spacer(Modifier.width(10.dp))
        Text(
            if (ok) okText else pendingText,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

private const val PERMISSION_COOLDOWN_MILLIS = 1_500L
private const val ADVANCE_COOLDOWN_MILLIS = 900L

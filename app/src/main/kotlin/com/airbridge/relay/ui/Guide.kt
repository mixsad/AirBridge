package com.airbridge.relay.ui

import androidx.compose.runtime.MutableState

import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.outlined.NorthEast
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material.icons.outlined.SouthWest
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Shield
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
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.airbridge.relay.core.AppGraph
import com.airbridge.relay.core.Relay
import com.airbridge.relay.data.CallForwardConfig
import com.airbridge.relay.data.ChannelConfig
import com.airbridge.relay.i18n.AppLanguage
import com.airbridge.relay.send.BarkSender
import com.airbridge.relay.send.GuideStep
import com.airbridge.relay.send.NtfySender
import com.airbridge.relay.send.NtfyTopic
import com.airbridge.relay.send.SendResult
import com.airbridge.relay.send.SenderRegistry
import com.airbridge.relay.service.RelayService
import com.airbridge.relay.telephony.CallForwardingManager
import com.airbridge.relay.util.DeviceOem
import com.airbridge.relay.util.Perms
import com.airbridge.relay.util.Recents
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/* ---------- 状态模型 ---------- */

/** 这台手机在首次引导里选定的角色；之后只能从设置「重走引导」重新选择。 */
internal enum class DeviceRole { SENDER, RECEIVER }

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
    val backgroundReady: Boolean,
    val channelReady: Boolean,
    val callForwardReady: Boolean
) {
    fun done(step: SetupStep): Boolean = when (step) {
        SetupStep.WELCOME, SetupStep.DONE -> true
        SetupStep.PERMISSIONS -> sms && phone && callLog && callPhone && postNotifications
        SetupStep.NOTIFICATION_ACCESS -> notificationListener
        SetupStep.BACKGROUND -> backgroundReady
        SetupStep.CHANNEL -> channelReady
        SetupStep.CALL_FORWARD -> callForwardReady
    }

    /** 第一个还没做完的步骤；全部做完返回 null。 */
    fun nextPending(): SetupStep? = SetupStep.entries.firstOrNull {
        it != SetupStep.WELCOME && it != SetupStep.DONE && !done(it)
    }
}

val ALL_PERMISSIONS = Perms.relayPermissions()

private fun setupStateFrom(snapshot: Perms.Snapshot): SetupState = SetupState(
    sms = snapshot.sms,
    phone = snapshot.phone,
    callLog = snapshot.callLog,
    callPhone = snapshot.callPhone,
    postNotifications = snapshot.postNotifications,
    notificationListener = snapshot.notificationListener,
    battery = snapshot.ignoreBatteryOptimizations,
    backgroundReady = backgroundGuideComplete(snapshot, AppGraph.settings.backgroundConfirmed),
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

internal class GuideNavigation(
    val step: MutableState<SetupStep>,
    val role: MutableState<DeviceRole?>,
    val intro: MutableState<Boolean>,
    val language: MutableState<Boolean>
) {
    fun back() {
        if (intro.value) intro.value = false
        else step.value = SetupStep.entries[(step.value.ordinal - 1).coerceAtLeast(0)]
    }
}

@Composable
internal fun rememberGuideNavigation(): GuideNavigation {
    val step = rememberSaveable { mutableStateOf(SetupStep.WELCOME) }
    val role = rememberSaveable { mutableStateOf<DeviceRole?>(null) }
    val intro = rememberSaveable { mutableStateOf(false) }
    val language = rememberSaveable { mutableStateOf(false) }
    return remember { GuideNavigation(step, role, intro, language) }
}

@Composable
internal fun GuideScreen(nav: GuideNavigation, onFinish: () -> Unit) {
    val context = LocalContext.current
    val revision = AppGraph.settings.revision.collectAsStateWithLifecycle().value
    val resumeTick = rememberResumeTick()
    var permissionTick by remember { mutableIntStateOf(0) }
    val state = rememberSetupState(revision, resumeTick + permissionTick)

    val steps = SetupStep.entries
    var step by nav.step
    var role by nav.role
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
    var receiverIntro by nav.intro
    var showLanguage by nav.language
    val language = AppLanguage.current
    val index = steps.indexOf(step)

    // 通道测试失败时不让"下一步"变成主按钮，避免测试没通过就糊里糊涂往下走
    var channelTestOk by rememberSaveable { mutableStateOf<Boolean?>(null) }

    // 权限弹窗的按钮在屏幕底部，和向导底部按钮几乎重合。连点"允许"时，
    // 弹窗切换的空隙里点击会落到我们的按钮上，所以这段时间一律不响应。
    var permissionInFlight by remember { mutableStateOf(false) }
    // 使用单调时间防连点，无需等待重组来重新启动冷却任务。
    var guardUntil by remember { mutableLongStateOf(0L) }

    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        permissionTick++
        permissionInFlight = false
        guardUntil = android.os.SystemClock.elapsedRealtime() + PERMISSION_COOLDOWN_MILLIS
    }

    fun requestPermissions() {
        if (permissionInFlight || android.os.SystemClock.elapsedRealtime() < guardUntil) return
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
        if (permissionInFlight || android.os.SystemClock.elapsedRealtime() < guardUntil) return
        if (receiverIntro) {
            guardUntil = android.os.SystemClock.elapsedRealtime() + ADVANCE_COOLDOWN_MILLIS
            finishAsReceiver()
            return
        }
        if (step == SetupStep.WELCOME) {
            when (role) {
                null -> return
                DeviceRole.RECEIVER -> {
                    guardUntil = android.os.SystemClock.elapsedRealtime() + ADVANCE_COOLDOWN_MILLIS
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
        guardUntil = android.os.SystemClock.elapsedRealtime() + ADVANCE_COOLDOWN_MILLIS
        // 用调用时的当前步骤算下一步，不依赖组合时算出来的序号
        val nextIndex = steps.indexOf(step) + 1
        if (nextIndex < steps.size) step = steps[nextIndex] else onFinish()
    }

    androidx.activity.compose.BackHandler(enabled = index > 0 || receiverIntro, onBack = nav::back)
    Column(Modifier.fillMaxSize().padding(horizontal = 24.dp)) {
        if (receiverIntro) {
            Column(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .signalGuideScroll(),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                GuideTitle("接收端准备", 1, 2)
                ReceiverIntroStep()
                Spacer(Modifier.height(8.dp))
            }
        } else {
            AnimatedContent(
                targetState = step,
                transitionSpec = {
                    val direction = if (targetState.ordinal >= initialState.ordinal) 1 else -1
                    (fadeIn(tween(210, 60)) + slideInHorizontally(tween(310)) { direction * it / 6 }) togetherWith
                        (fadeOut(tween(110)) + slideOutHorizontally(tween(190)) { -direction * it / 10 })
                },
                modifier = Modifier.weight(1f),
                label = "step"
            ) { current ->
                Column(
                    Modifier
                        .fillMaxSize()
                        .signalGuideScroll(),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    if (current != SetupStep.WELCOME) GuideTitle(current.title, current.ordinal, steps.size)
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
                            hideFromRecents = AppGraph.settings.hideFromRecents,
                            onToggleHideFromRecents = { on ->
                                AppGraph.settings.setHideFromRecents(on)
                                Recents.apply(context, on)
                            },
                            onPermissionChanged = { permissionTick++ }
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

        if (LocalKeyboardVisible.current) {
            Spacer(Modifier.height(8.dp))
        } else if (receiverIntro) {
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
        Text(
            "还需要在发送端选择 ntfy",
            style = MaterialTheme.typography.headlineSmall,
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
        Spacer(Modifier.height(14.dp))
        TipRow("锁屏后收不到消息时，请检查后台权限。")
    }
}

@Composable
internal fun GuideHeader(nav: GuideNavigation, onExit: (() -> Unit)?) {
    val index = if (nav.intro.value) 1 else nav.step.value.ordinal
    val total = if (nav.intro.value || nav.role.value == DeviceRole.RECEIVER) 2 else SetupStep.entries.size
    val language = AppLanguage.current
    Row(Modifier.fillMaxWidth().height(48.dp), verticalAlignment = Alignment.CenterVertically) {
        if (index == 0) {
            if (onExit != null) {
                NavigationBackButton(onExit)
                Spacer(Modifier.width(8.dp))
            }
            Wordmark()
        } else {
            NavigationBackButton(nav::back, "上一步")
            Text("0${index+1}   /   0$total", style = MaterialTheme.typography.labelMedium, color = mutedTextColor())
        }
        Spacer(Modifier.weight(1f))
        Row(Modifier.pressFade { nav.language.value = true }.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Language, "切换语言", tint = mutedTextColor(), modifier = Modifier.size(17.dp))
            Spacer(Modifier.width(6.dp))
            Text(AppLanguage.displayName(language), style = MaterialTheme.typography.labelMedium,
                color = mutedTextColor(), localize = false)
        }
    }
}

@Composable
private fun GuideTitle(title: String, index: Int, total: Int) {
    Column(Modifier.fillMaxWidth().padding(top = 8.dp)) {
        val progress by animateFloatAsState((index + 1f) / total, tween(340), label = "step")
        Box(Modifier.fillMaxWidth().height(3.dp).background(fillColor(), CircleShape)) {
            Box(Modifier.fillMaxWidth(progress).height(3.dp).background(accentColor(), CircleShape))
        }
        Spacer(Modifier.height(16.dp))
        Text(title, style = MaterialTheme.typography.headlineMedium)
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
                    role == null -> "下一步"
                    role == DeviceRole.RECEIVER -> "以接收端进入"
                    receiverPlatform == null -> "请先选择接收端"
                    else -> "开始设置"
                },
                onClick = onNext,
                modifier = Modifier.fillMaxWidth(),
                enabled = enabled && ready,
                scaleOnPress = false,
                triggerOnPress = true,
                icon = Icons.AutoMirrored.Rounded.ArrowForward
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
            }
        }
    }
}

/* ---------- 各步内容 ---------- */

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun WelcomeStep(
    role: DeviceRole?,
    onSelect: (DeviceRole) -> Unit,
    receiverPlatform: ReceiverPlatform?,
    onSelectPlatform: (ReceiverPlatform) -> Unit
) {
    val screen = LocalConfiguration.current.screenHeightDp
    val selecting = role == DeviceRole.SENDER
    val compact = screen < 720
    val platform = remember { BringIntoViewRequester() }
    LaunchedEffect(selecting) {
        if (selecting) {
            delay(370)
            platform.bringIntoView()
        }
    }
    Column(Modifier.fillMaxWidth()) {
        Spacer(Modifier.height(if (compact) 8.dp else 16.dp))
        Text("选择这台手机的角色", style = MaterialTheme.typography.headlineMedium, fontSize = 27.sp)
        Spacer(Modifier.height(if (compact) 10.dp else 20.dp))
        RoleChoice(Icons.Outlined.NorthEast, "发送端", "转发本机短信、通知和来电", role == DeviceRole.SENDER) {
            onSelect(DeviceRole.SENDER)
        }
        RoleChoice(Icons.Outlined.SouthWest, "接收端", "接收另一台手机的消息", role == DeviceRole.RECEIVER) {
            onSelect(DeviceRole.RECEIVER)
        }
        AnimatedVisibility(visible = selecting,
            enter = expandVertically(tween(300)) + fadeIn(tween(190, 90)),
            exit = shrinkVertically(tween(230)) + fadeOut(tween(100))) {
            Column(Modifier.fillMaxWidth().bringIntoViewRequester(platform).padding(top = if (compact) 8.dp else 16.dp)) {
                SectionCaption("接收端是什么手机？")
                Spacer(Modifier.height(10.dp))
                Segment(listOf("iPhone", "安卓手机"), receiverPlatform?.ordinal ?: -1) {
                    onSelectPlatform(ReceiverPlatform.entries[it])
                }
            }
        }
    }
}

@Composable
private fun RoleChoice(icon: ImageVector, title: String, summary: String, chosen: Boolean, onClick: () -> Unit) {
    val tint by animateColorAsState(if (chosen) accentColor() else MaterialTheme.colorScheme.onSurface, tween(230), label = "choice")
    Row(Modifier.fillMaxWidth().semantics { selected = chosen; role = Role.RadioButton }
        .rowPress(onClick = onClick).padding(vertical = if (LocalConfiguration.current.screenHeightDp < 720) 9.dp else 13.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(46.dp).background(if (chosen) actionColor() else fillColor(), CircleShape),
            contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = if (chosen) Color.White else tint, modifier = Modifier.size(23.dp))
        }
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = tint)
            Spacer(Modifier.height(3.dp))
            Text(summary, style = MaterialTheme.typography.bodySmall, color = mutedTextColor())
        }
        Spacer(Modifier.width(8.dp))
        Icon(if (chosen) Icons.Rounded.CheckCircle else Icons.Outlined.RadioButtonUnchecked, null,
            tint = if (chosen) accentColor() else MaterialTheme.colorScheme.outline, modifier = Modifier.size(23.dp))
    }
}

@Composable
private fun PermissionsStep(
    state: SetupState,
    busy: Boolean,
    onRequest: () -> Unit
) {
    GlassCard {
        Text("按需授权，之后可在状态页调整。", style = MaterialTheme.typography.bodyMedium, color = mutedTextColor())
        Spacer(Modifier.height(14.dp))
        PermRow("短信", "接收短信", state.sms)
        PermRow("电话状态", "知道有电话打进来", state.phone)
        PermRow("通话记录", "识别来电号码与时间", state.callLog)
        if (CallForwardingManager.supportsUssd) PermRow("拨打电话", "设置呼叫转移", state.callPhone)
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
        StatusDot(if (granted) SystemGreen else MaterialTheme.colorScheme.outline, size = 6.dp)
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
            color = if (granted) SystemGreen else mutedTextColor()
        )
    }
}

@Composable
private fun NotificationAccessStep(state: SetupState) {
    val context = LocalContext.current
    GlassCard {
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
    hideFromRecents: Boolean,
    onToggleHideFromRecents: (Boolean) -> Unit,
    onPermissionChanged: () -> Unit
) {
    var showVendors by rememberSaveable { mutableStateOf(false) }
    GlassCard {
        Text("允许后台运行，避免锁屏后转发中断。", style = MaterialTheme.typography.bodyMedium, color = mutedTextColor())
    }
    DevicePermissionGuide(onPermissionChanged = onPermissionChanged)
    Spacer(Modifier.height(12.dp))
    GlassCard(padding = PaddingValues(horizontal = 16.dp, vertical = 4.dp)) {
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
                        if (DeviceOem.isHuaweiLike) {
                            "鸿蒙上隐藏后无法在最近任务锁定，建议关闭"
                        } else {
                            "已隐藏最近任务，多数机型将无法用最近任务锁定保活"
                        }
                    } else {
                        if (DeviceOem.isHuaweiLike) {
                            "不出现在最近任务列表；本机建议保持关闭，改用最近任务锁定"
                        } else {
                            "不出现在最近任务列表；需要最近任务锁定保活时建议保持关闭"
                        }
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

/** 折叠开关：默认收起，展开后列出所有品牌的后台设置步骤。 */
@Composable
private fun VendorGuideRow(expanded: Boolean, onToggle: () -> Unit) {
    val rotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = tween(120),
        label = "vendorChevron"
    )
    SurfaceRow(onClick = onToggle) {
        Text(
            if (expanded) "收起所有品牌的后台设置步骤" else "查看所有品牌的后台设置步骤",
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
        HelpSteps("Bark  ·  iPhone", barkGuide)
        Spacer(Modifier.height(10.dp))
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
                            message = "剪贴板里没有内容，先在 Bark 首页点「复制」菜单复制密钥"
                        } else {
                            val parsed = BarkSender.extractKey(text)
                            if (parsed.isBlank()) {
                                resultOk = false
                                message = "没识别出 Device Key：请在 Bark 首页点「复制」菜单，选「复制密钥」或「复制地址和密钥」再粘贴"
                                onTestResult(null)
                            } else {
                                key = parsed
                                extracted = parsed != text.trim()
                                resultOk = false
                                message = null
                                onTestResult(null)
                            }
                        }
                    }
                    .padding(vertical = 4.dp, horizontal = 2.dp)
            )
        }
        if (extracted) {
            Spacer(Modifier.height(6.dp))
            Text(
                "已从粘贴的内容里取出 Device Key",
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
                    message = "没识别出 Device Key：请在 Bark 首页点「复制」菜单，选「复制密钥」或「复制地址和密钥」再粘贴"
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
            GuideStep("在另一台安卓上打开 AirBridge，首次引导里选择「接收端」。"),
            GuideStep("接收端在「接收」页填同一个服务器和主题，打开接收模式；发送端就在这里填同一套。"),
            GuideStep("主题名相当于密码，起一个别人猜不到的，比如 my-airbridge-7x9k2。")
        )
    }

    GlassCard {
        HelpSteps("ntfy  ·  Android", guide)
        Text("两端使用相同的服务器和主题。主题名请勿公开。", style = MaterialTheme.typography.bodySmall, color = mutedTextColor())
        Spacer(Modifier.height(18.dp))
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
                    if (!outcome.failed && !outcome.viaDialer) AppGraph.settings.setCallForwardActive(true)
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
            text = if (busy) "正在关闭…" else if (CallForwardingManager.supportsUssd) "关闭呼叫转移" else "关闭所选转移",
            onClick = {
                busy = true
                message = "正在依次关闭无条件 / 无应答 / 遇忙 / 不可及 …"
                CallForwardingManager.cancelAll(context, initial.simSlot, mode) { outcome ->
                    busy = false
                    message = outcome.message
                    if (!outcome.failed && !outcome.viaDialer) AppGraph.settings.setCallForwardActive(false)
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
        Spacer(Modifier.height(16.dp))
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
        StatusDot(if (ok) SystemGreen else mutedTextColor(), size = 6.dp)
        Spacer(Modifier.width(12.dp))
        Text(title, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Text(
            if (ok) "已就绪" else "未完成",
            style = MaterialTheme.typography.labelMedium,
            color = if (ok) SystemGreen else mutedTextColor()
        )
    }
}

@Composable
private fun StatusLine(ok: Boolean, okText: String, pendingText: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        StatusDot(if (ok) SystemGreen else mutedTextColor(), size = 6.dp)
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

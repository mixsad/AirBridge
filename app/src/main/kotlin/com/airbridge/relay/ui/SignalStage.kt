package com.airbridge.relay.ui

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.airbridge.relay.core.AppGraph
import com.airbridge.relay.receive.NtfyReceiver
import com.airbridge.relay.service.RelayService
import com.airbridge.relay.transfer.TransferClient
import com.airbridge.relay.transfer.TransferServer

// 页面只描述目标形状。时钟、粒子位置和速度始终留在同一块画布上。
@Composable
internal fun signalForm(
    guide: GuideNavigation?, subpage: String, tab: Tab, receiverMode: Boolean, revision: Long
): SignalForm {
    val quickOnline by com.airbridge.relay.transfer.QuickDrop.online.collectAsStateWithLifecycle()
    val client by TransferClient.state.collectAsStateWithLifecycle()
    val host by TransferServer.state.collectAsStateWithLifecycle()
    val hasSession = client !is TransferClient.State.Idle || host !is TransferServer.State.Stopped
    var hadSession by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(hasSession) { if (hasSession) hadSession = true }
    if (guide != null) return when {
        guide.intro.value -> SignalForm.INBOX
        else -> when (guide.step.value) {
            SetupStep.WELCOME -> if (guide.role.value == DeviceRole.RECEIVER) SignalForm.INBOX else SignalForm.LISTEN
            SetupStep.PERMISSIONS -> SignalForm.SHIELD
            SetupStep.NOTIFICATION_ACCESS -> SignalForm.BELL
            SetupStep.BACKGROUND -> SignalForm.ORB
            SetupStep.CHANNEL -> SignalForm.KNOT
            SetupStep.CALL_FORWARD -> SignalForm.FORWARD
            SetupStep.DONE -> SignalForm.LISTEN
        }
    }
    if (subpage == "settings") return SignalForm.IRIS
    if (subpage == "forward") return SignalForm.FORWARD
    return when (tab) {
        Tab.CHANNELS -> SignalForm.KNOT
        Tab.RULES -> SignalForm.FILTER
        Tab.LOGS -> SignalForm.HISTORY
        Tab.TRANSFER -> when {
            quickOnline -> SignalForm.BRIDGE
            client is TransferClient.State.Connected -> SignalForm.BRIDGE
            client is TransferClient.State.Connecting -> SignalForm.SEEK
            client is TransferClient.State.Failed -> SignalForm.SPLIT
            host is TransferServer.State.Running -> SignalForm.BRIDGE
            host is TransferServer.State.Starting -> SignalForm.SEEK
            host is TransferServer.State.Failed || hadSession -> SignalForm.SPLIT
            else -> SignalForm.WAVE
        }
        Tab.HOME -> if (receiverMode) {
            val receiver = remember(revision) { AppGraph.settings.receiver }
            val state by NtfyReceiver.state.collectAsStateWithLifecycle()
            when {
                !receiver.enabled && receiver.topic.isNotBlank() -> SignalForm.SPLIT
                receiver.topic.isBlank() -> SignalForm.INBOX
                state is NtfyReceiver.State.Connected -> SignalForm.ORB
                state is NtfyReceiver.State.Failed -> SignalForm.SPLIT
                else -> SignalForm.SEEK
            }
        } else {
            val running by RelayService.running.collectAsStateWithLifecycle()
            val listening = remember(revision) { AppGraph.settings.listening }
            val paused = remember(revision) { AppGraph.settings.rules.paused }
            when {
                !listening -> SignalForm.REST
                !running -> SignalForm.SPLIT
                paused -> SignalForm.PAUSE
                else -> SignalForm.LISTEN
            }
        }
    }
}

internal val LocalKeyboardVisible = compositionLocalOf { false }
private val LocalSheetHeight = compositionLocalOf { Dp.Infinity }
private val LocalDialogInset = staticCompositionLocalOf<MutableIntState?> { null }

@Composable
internal fun keyboardInset(): Int {
    val density = LocalDensity.current
    return (WindowInsets.ime.getBottom(density) - WindowInsets.navigationBars.getBottom(density)).coerceAtLeast(0)
}

@Composable
internal fun signalSheetModifier(): Modifier {
    // 高度约束放在内容上，保留 Material 弹层相对于整窗的底部锚点。
    val dialogInset = LocalDialogInset.current
    val ime = keyboardInset()
    SideEffect { dialogInset?.intValue = ime }
    DisposableEffect(dialogInset) { onDispose { dialogInset?.intValue = 0 } }
    val covered = with(LocalDensity.current) { ime.toDp() }
    return Modifier.heightIn(max = (LocalSheetHeight.current - covered).coerceAtLeast(118.dp))
}

@Composable
internal fun SignalStage(
    form: SignalForm,
    pager: TabPager<*>?,
    modifier: Modifier,
    header: @Composable () -> Unit,
    footer: @Composable () -> Unit,
    content: @Composable () -> Unit
) {
    val density = LocalDensity.current
    val ime = keyboardInset()
    val dialogInset = remember { mutableIntStateOf(0) }
    val touch = remember { SignalTouch() }
    BoxWithConstraints(modifier.fillMaxSize()) {
        val wide = maxWidth > maxHeight && maxWidth >= 560.dp
        val headerHeight = 57.dp
        val room = maxHeight - headerHeight
        val inset = with(density) { maxOf(ime, dialogInset.intValue).toDp() }
        val field = ((maxHeight - 400.dp) * .34f + 95.dp).coerceIn(100.dp, 258.dp)
            .coerceAtMost((room - inset - 168.dp).coerceAtLeast(62.dp))
        val sheetLimit = if (wide) Dp.Infinity else room - field - 50.dp
        CompositionLocalProvider(
            LocalKeyboardVisible provides (ime > 0),
            LocalDialogInset provides dialogInset,
            LocalSignalSpace provides (if (wide) 0.dp else field),
            LocalSignalTouch provides touch,
            LocalSheetHeight provides sheetLimit
        ) {
            Column(Modifier.fillMaxSize()) {
                Box(Modifier.fillMaxWidth().height(headerHeight).tabSwipe(pager).padding(start = 24.dp, end = 24.dp, top = 9.dp)) {
                    header()
                }
                // 横屏使用左右分栏。竖屏的锚点只由窗口高度决定，与导航和列表长度无关。
                Box(touch.observe(Modifier.fillMaxWidth().weight(1f))) {
                    val left = if (wide) this@BoxWithConstraints.maxWidth * .37f else 0.dp
                    SignalField(form, touch, if (wide) Modifier.width(left).fillMaxHeight().tabSwipe(pager)
                        else Modifier.fillMaxWidth().height(field))
                    // 前景从工具栏下沿开始。只有列表自身的初始留白随内容滚走，粒子在其后独立绘制。
                    Column(Modifier.fillMaxSize().padding(start = left).imePadding()) {
                        Box(Modifier.fillMaxWidth().weight(1f).clipToBounds()) { content() }
                        footer()
                    }
                }
            }
        }
    }
}

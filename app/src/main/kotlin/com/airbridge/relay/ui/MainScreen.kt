package com.airbridge.relay.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.airbridge.relay.core.AppGraph
import com.airbridge.relay.transfer.TransferLink
import com.airbridge.relay.update.ReleaseInfo
import com.airbridge.relay.update.UpdatePromptManager

enum class Tab(val label: String, val icon: ImageVector) {
    HOME("状态", Icons.Outlined.GraphicEq),
    TRANSFER("传输", Icons.Outlined.SwapHoriz),
    CHANNELS("通道", Icons.Outlined.Hub),
    RULES("规则", Icons.Outlined.Tune),
    LOGS("日志", Icons.Outlined.History)
}

private data class TabEntry(val tab: Tab, val label: String = tab.label, val icon: ImageVector = tab.icon)

private fun tabEntries(receiverMode: Boolean): List<TabEntry> =
    if (receiverMode) {
        listOf(TabEntry(Tab.HOME, "消息", Icons.Outlined.Inbox), TabEntry(Tab.TRANSFER), TabEntry(Tab.LOGS))
    } else Tab.entries.map { TabEntry(it) }

@Composable
fun MainScreen(
    onMinimalModeChange: (Boolean) -> Unit,
    focusReceivedId: Long? = null,
    onFocusConsumed: () -> Unit = {},
    transferLink: TransferLink? = null,
    onTransferLinkConsumed: () -> Unit = {}
) {
    val revision = AppGraph.settings.revision.collectAsStateWithLifecycle().value
    val onboardingDone = remember(revision) { AppGraph.settings.onboardingDone }

    // 重走引导只进入临时路由，保留已完成的首次引导标记。
    var subpage by rememberSaveable { mutableStateOf("") }

    val guide = if (!onboardingDone || subpage == "guide") rememberGuideNavigation() else null
    val context = LocalContext.current
    val receiverMode = remember(revision) { AppGraph.settings.receiverRole }
    val pages = rememberSaveableStateHolder()
    val tabs = remember(receiverMode) { tabEntries(receiverMode) }
    val order = remember(tabs) { tabs.map { it.tab } }
    val pager = rememberTabPager(order, if (transferLink != null) Tab.TRANSFER else Tab.HOME)
    var pendingRelease by remember { mutableStateOf<ReleaseInfo?>(null) }

    val resumeTick = rememberResumeTick()
    LaunchedEffect(onboardingDone, resumeTick, subpage) {
        if (onboardingDone && subpage.isEmpty()) {
            while (true) {
                UpdatePromptManager.onForeground(context)
                kotlinx.coroutines.delay(60 * 60 * 1000L)
            }
        }
    }
    val updatePrompt by UpdatePromptManager.prompt.collectAsStateWithLifecycle()
    LaunchedEffect(onboardingDone, receiverMode) {
        if (!onboardingDone) {
            subpage = ""
            pager.open(Tab.HOME)
        }
    }
    LaunchedEffect(onboardingDone, pager, focusReceivedId) {
        if (onboardingDone && focusReceivedId != null) {
            subpage = ""
            pager.open(Tab.HOME)
        }
    }
    LaunchedEffect(onboardingDone, pager, transferLink) {
        if (onboardingDone && transferLink != null) {
            subpage = ""
            pager.open(Tab.TRANSFER)
        }
    }
    fun goBack() {
        subpage = if (subpage == "guide") "settings" else ""
        pendingRelease = null
    }
    BackHandler(enabled = onboardingDone && subpage.isNotEmpty(), onBack = ::goBack)

    val form = signalForm(guide, subpage, pager.selected, receiverMode, revision)
    // 首次走完引导进入主界面时，在右侧边缘播放一次横滑光效提示，只播一次
    var swipeHint by remember { mutableStateOf(false) }
    LaunchedEffect(onboardingDone, subpage) {
        if (onboardingDone && subpage.isEmpty() && !AppGraph.settings.swipeHintShown) {
            AppGraph.settings.markSwipeHintShown()
            swipeHint = true
        }
    }
    GlassScaffold { inset ->
        SignalStage(
            form = form,
            pager = pager.takeIf { onboardingDone && subpage.isEmpty() },
            modifier = Modifier.padding(inset).consumeWindowInsets(inset),
            header = {
                when {
                    guide != null -> GuideHeader(guide, if (onboardingDone) ::goBack else null)
                    subpage.isNotEmpty() -> SubpageHeader(if (subpage == "forward") "呼叫转移" else "设置", ::goBack)
                    else -> AppHeader(if (receiverMode) "接收端" else "发送端") { subpage = "settings" }
                }
            },
            footer = {
                if (onboardingDone && subpage.isEmpty() && !LocalKeyboardVisible.current) {
                    TabBar(pager, tabs)
                }
            }
        ) {
            if (guide != null) {
                GuideScreen(guide, onFinish = {
                    subpage = ""
                    pager.open(Tab.HOME)
                    AppGraph.settings.setOnboardingDone(true)
                })
            } else {
                Box(Modifier.fillMaxSize()) {
                    AnimatedContent(
                        targetState = subpage,
                        modifier = Modifier.fillMaxSize(),
                        transitionSpec = {
                            val dx = if (targetState.isEmpty()) -1 else 1
                            (slideInHorizontally(tween(280)) { dx * it / 10 } + fadeIn(tween(210, 45))) togetherWith
                                (fadeOut(tween(105)) + slideOutHorizontally(tween(185)) { -dx * it / 16 })
                        },
                        label = "subpage"
                    ) { page ->
                        when (page) {
                            "settings" -> SettingsScreen(revision, onMinimalModeChange,
                                onReplayGuide = { subpage = "guide" }, initialRelease = pendingRelease)
                            "forward" -> CallForwardScreen(revision)
                            else -> TabPages(pager, pages) { current ->
                                when (current) {
                                    Tab.HOME -> if (receiverMode) {
                                        ReceiverScreen(
                                            revision = revision,
                                            active = pager.settled == Tab.HOME,
                                            focusReceivedId = focusReceivedId.takeIf { pager.selected == Tab.HOME },
                                            onFocusConsumed = onFocusConsumed
                                        )
                                    } else {
                                        HomeScreen(revision, onNavigate = pager::select,
                                            onOpenCallForward = { subpage = "forward" })
                                    }
                                    Tab.TRANSFER -> TransferScreen(
                                        transferLink = transferLink.takeIf { pager.selected == Tab.TRANSFER },
                                        onTransferLinkConsumed = onTransferLinkConsumed
                                    )
                                    Tab.CHANNELS -> ChannelsScreen(revision)
                                    Tab.RULES -> RulesScreen(revision)
                                    Tab.LOGS -> LogsScreen(
                                        revision = revision,
                                        onOpenChannels = { pager.select(if (receiverMode) Tab.HOME else Tab.CHANNELS) }
                                    )
                                }
                            }
                        }
                    }
                    if (swipeHint) {
                        SwipeHint(color = accentColor(), onFinished = { swipeHint = false })
                    }
                }
            }
        }
        if (onboardingDone) UpdatePromptHost(
            prompt = updatePrompt,
            onOpenUpdate = { release ->
                UpdatePromptManager.dismiss()
                pendingRelease = release
                subpage = "settings"
            }
        )
    }
}

// 指示器连贯移动，图标和文字留在原位，保持点击区域稳定。
@Composable
private fun TabBar(pager: TabPager<Tab>, entries: List<TabEntry>) {
    val selected = pager.selected
    val direction = if (LocalLayoutDirection.current == LayoutDirection.Ltr) 1f else -1f
    Box(Modifier.fillMaxWidth().tabSwipe(pager).background(themeMix(Color.White, Color(0xFF0E111A)))
        .navigationBarsPadding().padding(horizontal = 8.dp)) {
        Box(
            Modifier.fillMaxWidth(1f / entries.size).graphicsLayer {
                translationX = size.width * pager.position * direction
            },
            contentAlignment = Alignment.TopCenter
        ) {
            Box(Modifier.size(22.dp, 3.dp).background(accentColor(), CircleShape))
        }
        Row(Modifier.fillMaxWidth().heightIn(min = 70.dp)) {
            entries.forEach { entry ->
                val active = entry.tab == selected
                val tone by animateColorAsState(if (active) accentColor() else mutedTextColor(), tween(190), label = "tint")
                val scale = animateFloatAsState(if (active) 1.08f else 1f, spring(.76f, 580f), label = "lift")
                Column(
                    Modifier.weight(1f).semantics { this.selected = active; role = Role.Tab }
                        .pressFade { pager.select(entry.tab) }.padding(top = 13.dp, bottom = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(entry.icon, null, tint = tone, modifier = Modifier.size(23.dp).graphicsLayer {
                        scaleX = scale.value
                        scaleY = scale.value
                    })
                    Spacer(Modifier.height(5.dp))
                    Text(entry.label, style = MaterialTheme.typography.labelSmall, color = tone,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                }
            }
        }
    }
}

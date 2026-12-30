package com.airbridge.relay.classic

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.List
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.Inbox
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Tune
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.airbridge.relay.core.AppGraph
import com.airbridge.relay.transfer.TransferLink
import com.airbridge.relay.ui.SwipeHint
import com.airbridge.relay.ui.TabPager
import com.airbridge.relay.ui.TabPages
import com.airbridge.relay.ui.rememberTabPager
import com.airbridge.relay.ui.tabSwipe
import com.airbridge.relay.update.ReleaseInfo
import com.airbridge.relay.update.UpdatePromptManager

enum class Tab(val label: String, val icon: ImageVector) {
    HOME("状态", Icons.Rounded.Dashboard),
    TRANSFER("传输", Icons.Rounded.SwapHoriz),
    CHANNELS("通道", Icons.AutoMirrored.Rounded.Send),
    RULES("规则", Icons.Rounded.Tune),
    LOGS("日志", Icons.AutoMirrored.Rounded.List)
}

private data class TabEntry(val tab: Tab, val label: String, val icon: ImageVector)

/** 按角色显示标签：发送端 5 个；接收端只保留「消息 / 传输 / 日志」，不再单独放接收入口。 */
private fun tabEntries(receiverMode: Boolean): List<TabEntry> =
    if (receiverMode) {
        listOf(
            TabEntry(Tab.HOME, "消息", Icons.Rounded.Inbox),
            TabEntry(Tab.TRANSFER, "传输", Icons.Rounded.SwapHoriz),
            TabEntry(Tab.LOGS, "日志", Icons.AutoMirrored.Rounded.List)
        )
    } else {
        listOf(
            TabEntry(Tab.HOME, "状态", Icons.Rounded.Dashboard),
            TabEntry(Tab.TRANSFER, "传输", Icons.Rounded.SwapHoriz),
            TabEntry(Tab.CHANNELS, "通道", Icons.AutoMirrored.Rounded.Send),
            TabEntry(Tab.RULES, "规则", Icons.Rounded.Tune),
            TabEntry(Tab.LOGS, "日志", Icons.AutoMirrored.Rounded.List)
        )
    }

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

    if (!onboardingDone) {
        LaunchedEffect(Unit) {
            subpage = ""
        }
        GuideScreen(onFinish = { AppGraph.settings.setOnboardingDone(true) })
        return
    }

    val context = LocalContext.current
    val receiverMode = remember(revision) { AppGraph.settings.receiverRole }
    val tabs = remember(receiverMode) { tabEntries(receiverMode) }
    val order = remember(tabs) { tabs.map { it.tab } }
    val pager = rememberTabPager(order, if (transferLink != null) Tab.TRANSFER else Tab.HOME)
    var pendingRelease by remember { mutableStateOf<ReleaseInfo?>(null) }

    // 回到前台或从设置返回主页时检查：每天最多自动检查一次更新，红标版本会持续拦截
    val resumeTick = rememberResumeTick()
    LaunchedEffect(resumeTick, subpage) {
        if (subpage.isEmpty()) UpdatePromptManager.onForeground(context)
    }
    // 长时间停在前台时也按小时唤醒一次，跨天后仍能自动检查
    LaunchedEffect(Unit) {
        while (true) {
            kotlinx.coroutines.delay(60 * 60 * 1000L)
            if (subpage.isEmpty()) UpdatePromptManager.onForeground(context)
        }
    }
    val updatePrompt by UpdatePromptManager.prompt.collectAsStateWithLifecycle()

    val pages = rememberSaveableStateHolder()

    // 点通知进来：关掉二级页，接收端首页就是消息页，由 ReceiverScreen 打开对应消息详情
    LaunchedEffect(pager, focusReceivedId) {
        if (focusReceivedId != null) {
            subpage = ""
            pager.open(Tab.HOME)
        }
    }

    // 扫码深链进来：关掉二级页并切到传输页，由 TransferScreen 发起连接
    LaunchedEffect(pager, transferLink) {
        if (transferLink != null) {
            subpage = ""
            pager.open(Tab.TRANSFER)
        }
    }

    fun goBack() {
        subpage = if (subpage == "guide") "settings" else ""
        pendingRelease = null
    }
    BackHandler(enabled = subpage.isNotEmpty(), onBack = ::goBack)

    // 首次进入主界面时，在右侧边缘播放一次横滑光效提示，只播一次
    var swipeHint by remember { mutableStateOf(false) }
    LaunchedEffect(subpage) {
        if (subpage.isEmpty() && !AppGraph.settings.swipeHintShown) {
            AppGraph.settings.markSwipeHintShown()
            swipeHint = true
        }
    }

    Box(Modifier.fillMaxSize()) {
        AnimatedContent(
            targetState = subpage,
            modifier = Modifier.fillMaxSize(),
            transitionSpec = {
                if (targetState.isNotEmpty()) {
                    (slideInHorizontally(tween(220, easing = FastOutSlowInEasing)) { it / 9 } + fadeIn(tween(130))) togetherWith
                        (fadeOut(tween(90)) + scaleOut(tween(140, easing = FastOutSlowInEasing), targetScale = 0.992f))
                } else {
                    (fadeIn(tween(140, easing = FastOutSlowInEasing)) +
                        scaleIn(tween(190, easing = FastOutSlowInEasing), initialScale = 0.996f)) togetherWith
                        fadeOut(tween(90))
                }
            },
            label = "subpage"
        ) { page ->
            when (page) {
                "settings" -> SettingsScreen(
                    onMinimalModeChange = onMinimalModeChange,
                    revision = revision,
                    onBack = ::goBack,
                    onReplayGuide = { subpage = "guide" },
                    initialRelease = pendingRelease
                )
                "guide" -> GuideScreen(onExit = ::goBack, onFinish = {
                    subpage = ""
                    pager.open(Tab.HOME)
                })
                "forward" -> GlassScaffold { padding -> CallForwardScreen(revision, padding, ::goBack) }
                else -> GlassScaffold(bottomBar = { TabBar(pager, tabs) }) { padding ->
                    TabPages(pager, pages, Modifier.padding(padding)) { current ->
                        when (current) {
                            Tab.HOME -> if (receiverMode) {
                                ReceiverScreen(
                                    revision = revision,
                                    active = pager.settled == Tab.HOME,
                                    focusReceivedId = focusReceivedId.takeIf { pager.selected == Tab.HOME },
                                    onFocusConsumed = onFocusConsumed,
                                    onOpenSettings = { subpage = "settings" }
                                )
                            } else {
                                HomeScreen(
                                    revision = revision,
                                    onNavigate = pager::select,
                                    onOpenSettings = { subpage = "settings" },
                                    onOpenCallForward = { subpage = "forward" }
                                )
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
        }
        if (swipeHint) {
            SwipeHint(color = MaterialTheme.colorScheme.primary, onFinished = { swipeHint = false })
        }
        UpdatePromptHost(
            prompt = updatePrompt,
            onOpenUpdate = { release ->
                UpdatePromptManager.dismiss()
                pendingRelease = release
                subpage = "settings"
            }
        )
    }
}

/** 贴底标签栏：圆角玻璃底、选中项淡蓝胶囊和弹性缩放。 */
@Composable
private fun TabBar(pager: TabPager<Tab>, entries: List<TabEntry>) {
    val selected = pager.selected
    val accent = MaterialTheme.colorScheme.primary
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)

    val base = themeMix(Color.White, Color(0xFF1B1B1F))
    Column(
        Modifier
            .fillMaxWidth()
            .tabSwipe(pager)
            .shadow(
                elevation = 16.dp,
                shape = shape,
                clip = false,
                ambientColor = Color.Black.copy(alpha = themeMix(0.05f, 0.30f)),
                spotColor = Color.Black.copy(alpha = themeMix(0.10f, 0.40f))
            )
            .clip(shape)
            .background(base.copy(alpha = 0.62f))
            .background(
                Brush.verticalGradient(
                    listOf(
                        Color.White.copy(alpha = themeMix(0.55f, 0.14f)),
                        Color.White.copy(alpha = 0f)
                    )
                )
            )
            .border(
                1.dp,
                Brush.verticalGradient(
                    listOf(
                        Color.White.copy(alpha = themeMix(1f, 0.34f)),
                        Color.White.copy(alpha = themeMix(0.45f, 0.08f))
                    )
                ),
                shape
            )
            .navigationBarsPadding()
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp)
                .drawBehind {
                    val gap = 4.dp.roundToPx()
                    val step = (size.width + gap) / entries.size
                    val position = if (layoutDirection == LayoutDirection.Ltr) pager.position
                        else entries.lastIndex - pager.position
                    drawRoundRect(
                        color = accent.copy(alpha = .11f),
                        topLeft = Offset(position * step, 0f),
                        size = Size((step - gap).coerceAtLeast(0f), size.height),
                        cornerRadius = CornerRadius(16.dp.toPx())
                    )
                },
            horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(4.dp)
        ) {
            entries.forEach { item ->
                val isSelected = item.tab == selected
                val tint by animateColorAsState(
                    targetValue = if (isSelected) accent else muted,
                    animationSpec = tween(110),
                    label = "tabTint"
                )
                val iconScale by animateFloatAsState(
                    targetValue = if (isSelected) 1f else 0.9f,
                    animationSpec = spring(dampingRatio = 0.76f, stiffness = 900f),
                    label = "tabScale"
                )
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(16.dp))
                        .semantics { this.selected = isSelected; role = Role.Tab }
                        .pressFade { pager.select(item.tab) }
                        .padding(vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        item.icon,
                        contentDescription = item.label,
                        tint = tint,
                        modifier = Modifier
                            .size(23.dp)
                            .scale(iconScale)
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        item.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = tint,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

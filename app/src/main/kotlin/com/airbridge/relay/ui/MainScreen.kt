package com.airbridge.relay.ui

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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.airbridge.relay.core.AppGraph
import com.airbridge.relay.transfer.TransferLink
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
    focusReceivedId: Long? = null,
    onFocusConsumed: () -> Unit = {},
    transferLink: TransferLink? = null,
    onTransferLinkConsumed: () -> Unit = {}
) {
    val revision = AppGraph.settings.revision.collectAsStateWithLifecycle().value
    val onboardingDone = remember(revision) { AppGraph.settings.onboardingDone }

    // 状态提前声明：从设置里重走引导时，回来要清掉之前的二级页
    var tab by rememberSaveable {
        mutableStateOf(if (transferLink != null) Tab.TRANSFER else Tab.HOME)
    }
    var subpage by rememberSaveable { mutableStateOf("") }

    if (!onboardingDone) {
        LaunchedEffect(Unit) {
            subpage = ""
            tab = Tab.HOME
        }
        GuideScreen(onFinish = { AppGraph.settings.setOnboardingDone(true) })
        return
    }

    val context = LocalContext.current
    val receiverMode = remember(revision) { AppGraph.settings.receiverRole }
    val tabs = remember(receiverMode) { tabEntries(receiverMode) }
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

    // 角色切换后如果当前标签在新角色下不存在，回到首页
    LaunchedEffect(receiverMode) {
        if (tabs.none { it.tab == tab }) tab = Tab.HOME
    }

    // 点通知进来：关掉二级页，接收端首页就是消息页，由 ReceiverScreen 打开对应消息详情
    LaunchedEffect(focusReceivedId) {
        if (focusReceivedId != null) {
            subpage = ""
            tab = Tab.HOME
        }
    }

    // 扫码深链进来：关掉二级页并切到传输页，由 TransferScreen 发起连接
    LaunchedEffect(transferLink) {
        if (transferLink != null) {
            subpage = ""
            tab = Tab.TRANSFER
        }
    }

    BackHandler(enabled = subpage.isNotEmpty()) { subpage = "" }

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
                    revision = revision,
                    onBack = {
                        subpage = ""
                        pendingRelease = null
                    },
                    initialRelease = pendingRelease
                )
                "forward" -> CallForwardScreen(revision, onBack = { subpage = "" })
                else -> GlassScaffold(
                bottomBar = { TabBar(selected = tab, entries = tabs, onSelect = { tab = it }) }
            ) { padding ->
                AnimatedContent(
                    targetState = tab,
                    transitionSpec = {
                        (fadeIn(tween(140, easing = FastOutSlowInEasing)) +
                            scaleIn(tween(180, easing = FastOutSlowInEasing), initialScale = 0.992f)) togetherWith
                            fadeOut(tween(90))
                    },
                    modifier = Modifier.padding(padding),
                    label = "tab"
                ) { current ->
                    when (current) {
                        Tab.HOME -> if (receiverMode) {
                            ReceiverScreen(
                                revision = revision,
                                focusReceivedId = focusReceivedId,
                                onFocusConsumed = onFocusConsumed,
                                onOpenSettings = { subpage = "settings" }
                            )
                        } else {
                            HomeScreen(
                                revision = revision,
                                onNavigate = { tab = it },
                                onOpenSettings = { subpage = "settings" },
                                onOpenCallForward = { subpage = "forward" }
                            )
                        }
                        Tab.TRANSFER -> TransferScreen(
                            transferLink = transferLink,
                            onTransferLinkConsumed = onTransferLinkConsumed
                        )
                        Tab.CHANNELS -> ChannelsScreen(revision)
                        Tab.RULES -> RulesScreen(revision)
                        Tab.LOGS -> LogsScreen(
                            revision = revision,
                            onOpenChannels = { tab = Tab.CHANNELS }
                        )
                    }
                }
            }
        }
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
private fun TabBar(selected: Tab, entries: List<TabEntry>, onSelect: (Tab) -> Unit) {
    val accent = MaterialTheme.colorScheme.primary
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)

    val dark = isAppDark()
    val base = if (dark) Color(0xFF1B1B1F) else Color.White
    Column(
        Modifier
            .fillMaxWidth()
            .shadow(
                elevation = 16.dp,
                shape = shape,
                clip = false,
                ambientColor = Color.Black.copy(alpha = if (dark) 0.30f else 0.05f),
                spotColor = Color.Black.copy(alpha = if (dark) 0.40f else 0.10f)
            )
            .clip(shape)
            .background(base.copy(alpha = if (dark) 0.62f else 0.62f))
            .background(
                Brush.verticalGradient(
                    listOf(
                        Color.White.copy(alpha = if (dark) 0.14f else 0.55f),
                        Color.White.copy(alpha = 0f)
                    )
                )
            )
            .border(
                1.dp,
                Brush.verticalGradient(
                    listOf(
                        Color.White.copy(alpha = if (dark) 0.34f else 1f),
                        Color.White.copy(alpha = if (dark) 0.08f else 0.45f)
                    )
                ),
                shape
            )
            .navigationBarsPadding()
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(4.dp)
        ) {
            entries.forEach { item ->
                val isSelected = item.tab == selected
                val tint by animateColorAsState(
                    targetValue = if (isSelected) accent else muted,
                    animationSpec = tween(110),
                    label = "tabTint"
                )
                val pill by animateColorAsState(
                    targetValue = if (isSelected) accent.copy(alpha = 0.11f) else Color.Transparent,
                    animationSpec = tween(110),
                    label = "tabPill"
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
                        .background(pill)
                        .pressFade { onSelect(item.tab) }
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

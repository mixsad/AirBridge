package com.airbridge.relay.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.List
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.Inbox
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.airbridge.relay.core.AppGraph
import com.airbridge.relay.transfer.TransferLink

enum class Tab(val label: String, val icon: ImageVector) {
    HOME("状态", Icons.Rounded.Dashboard),
    RECEIVER("接收", Icons.Rounded.Inbox),
    TRANSFER("传输", Icons.Rounded.SwapHoriz),
    CHANNELS("通道", Icons.AutoMirrored.Rounded.Send),
    RULES("规则", Icons.Rounded.Tune),
    LOGS("日志", Icons.AutoMirrored.Rounded.List)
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

    if (!onboardingDone) {
        GuideScreen(onFinish = { AppGraph.settings.setOnboardingDone(true) })
        return
    }

    var tab by rememberSaveable {
        // 只做接收端的手机上，打开 App 直接进接收页；扫码深链进入时直接停在传输页
        mutableStateOf(
            when {
                transferLink != null -> Tab.TRANSFER
                AppGraph.settings.receiver.enabled -> Tab.RECEIVER
                else -> Tab.HOME
            }
        )
    }
    // 二级页：空串是主页，settings / forward 分别是设置和呼叫转移
    var subpage by rememberSaveable { mutableStateOf("") }

    // 点通知进来：关掉二级页，切到接收页后再由 ReceiverScreen 打开对应消息详情
    LaunchedEffect(focusReceivedId) {
        if (focusReceivedId != null) {
            subpage = ""
            tab = Tab.RECEIVER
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

    AnimatedContent(
        targetState = subpage,
        modifier = Modifier.fillMaxSize(),
        transitionSpec = {
            if (targetState.isNotEmpty()) {
                (slideInHorizontally(tween(280)) { it / 5 } + fadeIn(tween(200))) togetherWith
                    fadeOut(tween(150))
            } else {
                fadeIn(tween(220)) togetherWith fadeOut(tween(140))
            }
        },
        label = "subpage"
    ) { page ->
        when (page) {
            "settings" -> SettingsScreen(revision, onBack = { subpage = "" })
            "forward" -> CallForwardScreen(revision, onBack = { subpage = "" })
            else -> GlassScaffold(
                bottomBar = { TabBar(selected = tab, onSelect = { tab = it }) }
            ) { padding ->
                AnimatedContent(
                    targetState = tab,
                    transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(120)) },
                    modifier = Modifier.padding(padding),
                    label = "tab"
                ) { current ->
                    when (current) {
                        Tab.HOME -> HomeScreen(
                            revision = revision,
                            onNavigate = { tab = it },
                            onOpenSettings = { subpage = "settings" },
                            onOpenCallForward = { subpage = "forward" }
                        )
                        Tab.RECEIVER -> ReceiverScreen(
                            revision = revision,
                            focusReceivedId = focusReceivedId,
                            onFocusConsumed = onFocusConsumed
                        )
                        Tab.TRANSFER -> TransferScreen(
                            transferLink = transferLink,
                            onTransferLinkConsumed = onTransferLinkConsumed
                        )
                        Tab.CHANNELS -> ChannelsScreen(revision)
                        Tab.RULES -> RulesScreen(revision)
                        Tab.LOGS -> LogsScreen()
                    }
                }
            }
        }
    }
}

/** 贴底标签栏：发丝线分隔，选中项变成强调色。 */
@Composable
private fun TabBar(selected: Tab, onSelect: (Tab) -> Unit) {
    val accent = MaterialTheme.colorScheme.primary
    val muted = MaterialTheme.colorScheme.onSurfaceVariant

    Column(
        Modifier
            .fillMaxWidth()
            .background(cardColor())
            .navigationBarsPadding()
    ) {
        Hairline()
        Row(
            Modifier
                .fillMaxWidth()
                .padding(top = 8.dp, bottom = 6.dp)
        ) {
            Tab.entries.forEach { item ->
                val isSelected = item == selected
                val tint by animateColorAsState(
                    targetValue = if (isSelected) accent else muted,
                    animationSpec = tween(200),
                    label = "tabTint"
                )
                val iconScale by animateFloatAsState(
                    targetValue = if (isSelected) 1f else 0.94f,
                    animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMedium),
                    label = "tabScale"
                )
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .pressFade { onSelect(item) }
                        .padding(vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        item.icon,
                        contentDescription = item.label,
                        tint = tint,
                        modifier = Modifier
                            .size(24.dp)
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

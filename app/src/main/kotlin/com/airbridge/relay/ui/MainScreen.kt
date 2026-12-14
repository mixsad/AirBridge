package com.airbridge.relay.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.List
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.Inbox
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.activity.compose.BackHandler
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.airbridge.relay.core.AppGraph
import kotlin.math.roundToInt

enum class Tab(val label: String, val icon: ImageVector) {
    HOME("状态", Icons.Rounded.Dashboard),
    RECEIVER("接收", Icons.Rounded.Inbox),
    CHANNELS("通道", Icons.AutoMirrored.Rounded.Send),
    RULES("规则", Icons.Rounded.Tune),
    CALL_FORWARD("转移", Icons.Rounded.Call),
    LOGS("日志", Icons.AutoMirrored.Rounded.List)
}

@Composable
fun MainScreen() {
    val revision = AppGraph.settings.revision.collectAsStateWithLifecycle().value
    val onboardingDone = remember(revision) { AppGraph.settings.onboardingDone }

    if (!onboardingDone) {
        GuideScreen(onFinish = { AppGraph.settings.setOnboardingDone(true) })
        return
    }

    var tab by rememberSaveable {
        // 只做接收端的手机上，打开 App 直接进接收页
        mutableStateOf(if (AppGraph.settings.receiver.enabled) Tab.RECEIVER else Tab.HOME)
    }
    var showSettings by rememberSaveable { mutableStateOf(false) }

    if (showSettings) {
        BackHandler { showSettings = false }
        SettingsScreen(revision, onBack = { showSettings = false })
        return
    }

    GlassScaffold(
        bottomBar = { GlassTabBar(selected = tab, onSelect = { tab = it }) }
    ) { padding ->
        AnimatedContent(
            targetState = tab,
            transitionSpec = { fadeIn(tween(260)) togetherWith fadeOut(tween(180)) },
            modifier = Modifier.padding(padding),
            label = "tab"
        ) { current ->
            when (current) {
                Tab.HOME -> HomeScreen(
                    revision = revision,
                    onNavigate = { tab = it },
                    onOpenSettings = { showSettings = true }
                )
                Tab.RECEIVER -> ReceiverScreen(revision)
                Tab.CHANNELS -> ChannelsScreen(revision)
                Tab.RULES -> RulesScreen(revision)
                Tab.CALL_FORWARD -> CallForwardScreen(revision)
                Tab.LOGS -> LogsScreen()
            }
        }
    }
}

/** 悬浮的玻璃标签栏，选中的高亮胶囊会在标签之间滑动。 */
@Composable
private fun GlassTabBar(selected: Tab, onSelect: (Tab) -> Unit) {
    val dark = isAppDark()
    val density = LocalDensity.current
    val tabs = Tab.entries
    val index = tabs.indexOf(selected)

    val positions = remember { mutableStateMapOf<Int, Float>() }
    var itemWidth by remember { mutableFloatStateOf(0f) }
    var itemHeight by remember { mutableFloatStateOf(0f) }

    val indicatorX by animateFloatAsState(
        targetValue = positions[index] ?: 0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "indicator"
    )

    Box(
        Modifier
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(30.dp))
            .background(
                if (dark) {
                    Brush.verticalGradient(listOf(Color.White.copy(0.16f), Color.White.copy(0.07f)))
                } else {
                    Brush.verticalGradient(listOf(Color.White.copy(0.88f), Color.White.copy(0.64f)))
                }
            )
            .border(
                width = 1.dp,
                brush = Brush.verticalGradient(
                    if (dark) {
                        listOf(Color.White.copy(0.40f), Color.White.copy(0.06f))
                    } else {
                        listOf(Color.White.copy(0.98f), Color.White.copy(0.36f))
                    }
                ),
                shape = RoundedCornerShape(30.dp)
            )
    ) {
        if (itemWidth > 0f && itemHeight > 0f) {
            Box(
                Modifier
                    .offset { IntOffset(indicatorX.roundToInt(), 0) }
                    .width(with(density) { itemWidth.toDp() })
                    .height(with(density) { itemHeight.toDp() })
                    .padding(5.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(Brush.horizontalGradient(listOf(SystemBlue, SystemCyan)))
            )
        }

        Row(Modifier.fillMaxWidth()) {
            tabs.forEachIndexed { i, item ->
                val isSelected = item == selected
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .onGloballyPositioned {
                            positions[i] = it.positionInParent().x
                            itemWidth = it.size.width.toFloat()
                            itemHeight = it.size.height.toFloat()
                        }
                        .bounceClick { onSelect(item) }
                        .padding(horizontal = 4.dp, vertical = 9.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        item.icon,
                        contentDescription = item.label,
                        tint = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        item.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

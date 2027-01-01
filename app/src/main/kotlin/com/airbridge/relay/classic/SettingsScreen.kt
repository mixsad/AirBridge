package com.airbridge.relay.classic

import com.airbridge.relay.ui.SubpageHeader
import com.airbridge.relay.ui.SettingsSheetBody
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.Reply
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.HelpOutline
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.airbridge.relay.BuildConfig
import com.airbridge.relay.R
import com.airbridge.relay.core.AppGraph
import com.airbridge.relay.data.ThemeMode
import com.airbridge.relay.feedback.FeedbackResult
import com.airbridge.relay.feedback.FeedbackSender
import com.airbridge.relay.i18n.AppLanguage
import com.airbridge.relay.quick.QuickControlCenter
import com.airbridge.relay.quick.QuickTileKind
import com.airbridge.relay.update.ReleaseInfo
import com.airbridge.relay.update.UpdateChecker
import com.airbridge.relay.update.UpdateDownloadState
import com.airbridge.relay.update.UpdateDownloader
import com.airbridge.relay.update.UpdateResult
import com.airbridge.relay.util.AppReset
import com.airbridge.relay.util.Perms
import com.airbridge.relay.util.Recents
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * 设置页：外观、版本与更新、作者、许可与隐私、期望功能。
 *
 * 齿轮入口在状态页右上角，进入后隐藏底部标签栏，返回键回到原来的标签。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    revision: Long,
    onMinimalModeChange: (Boolean) -> Unit,
    onReplayGuide: () -> Unit,
    onBack: () -> Unit,
    initialRelease: ReleaseInfo? = null
) {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val scope = rememberCoroutineScope()

    val themeMode = remember(revision) { AppGraph.settings.themeMode }
    val language = remember(revision) { AppGraph.settings.language }
    val hideFromRecents = remember(revision) { AppGraph.settings.hideFromRecents }
    val hideForeground = remember(revision) { AppGraph.settings.hideForegroundNotification }
    val receiverRole = remember(revision) { AppGraph.settings.receiverRole }
    val deviceTag = remember(revision) { AppGraph.settings.deviceTag }
    val remoteReply = remember(revision) { AppGraph.settings.remoteReplyEnabled }

    var checking by remember { mutableStateOf(false) }
    var updateResult by remember { mutableStateOf<UpdateResult?>(null) }
    var releaseSheet by remember { mutableStateOf<ReleaseInfo?>(initialRelease) }
    var showHistory by rememberSaveable { mutableStateOf(false) }
    var showLanguage by rememberSaveable { mutableStateOf(false) }
    var showReset by rememberSaveable { mutableStateOf(false) }
    var showFaq by rememberSaveable { mutableStateOf(false) }
    var showDeviceTag by rememberSaveable { mutableStateOf(false) }
    var showRemoteReply by rememberSaveable { mutableStateOf(false) }

    var feedbackKind by rememberSaveable { mutableStateOf(FeedbackSender.KIND_FEATURE) }
    var feedbackText by rememberSaveable { mutableStateOf("") }
    var feedbackContact by rememberSaveable { mutableStateOf("") }
    var sending by remember { mutableStateOf(false) }
    var feedbackMessage by remember { mutableStateOf<String?>(null) }
    var feedbackOk by remember { mutableStateOf(false) }
    var showTip by rememberSaveable { mutableStateOf(false) }
    val feedbackConfigured = remember { FeedbackSender.configured }

    fun setHideForeground(value: Boolean) {
        AppGraph.settings.setHideForegroundNotification(value)
        if (!value) return
        val hint = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
            "在通知栏把 AirBridge 的常驻通知滑掉即可，之后不会再重新弹出"
        } else {
            "需要 Android 13 及以上才支持隐藏常驻通知"
        }
        Toast.makeText(context, AppLanguage.translate(hint), Toast.LENGTH_LONG).show()
    }

    GlassScaffold { padding ->
        SubpageList("设置", onBack, padding) {
            item {
                Spacer(Modifier.height(22.dp))
                SectionCaption("外观")
                Spacer(Modifier.height(8.dp))
                GlassCard(padding = PaddingValues(8.dp)) {
                    ThemeSegment(themeMode) { AppGraph.settings.updateThemeMode(it) }
                    Spacer(Modifier.height(6.dp))
                    Hairline(start = 8.dp)
                    com.airbridge.relay.ui.MinimalModeRow(classic = true, onChange = onMinimalModeChange)
                    Hairline(start = 8.dp)
                    SurfaceRow(
                        modifier = Modifier.padding(horizontal = 8.dp),
                        onClick = { showLanguage = true }
                    ) {
                        Box(
                            Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(11.dp))
                                .background(fillColor()),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Rounded.Language,
                                contentDescription = null,
                                tint = accentColor(),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Text(
                            "语言",
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            AppLanguage.displayName(language),
                            style = MaterialTheme.typography.bodySmall,
                            color = mutedTextColor(),
                            localize = false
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
            }

            item {
                Spacer(Modifier.height(24.dp))
                SectionCaption("后台")
                Spacer(Modifier.height(8.dp))
                GlassCard(padding = PaddingValues(horizontal = 16.dp, vertical = 14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("隐藏后台", style = MaterialTheme.typography.bodyLarge)
                            Spacer(Modifier.height(2.dp))
                            Text(
                                "不在最近任务列表显示，一键清理后台时不会误删；随时可从桌面图标重新打开。",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        GlassSwitch(checked = hideFromRecents, onCheckedChange = {
                            AppGraph.settings.setHideFromRecents(it)
                            Recents.apply(context, it)
                        })
                    }
                    Spacer(Modifier.height(10.dp))
                    Hairline()
                    Spacer(Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("隐藏前台通知", style = MaterialTheme.typography.bodyLarge)
                            Spacer(Modifier.height(2.dp))
                            Text(
                                "开启后可在通知栏滑掉常驻通知，之后不会再弹出，服务仍在后台运行（Android 13 及以上）",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        GlassSwitch(checked = hideForeground, onCheckedChange = {
                            setHideForeground(it)
                        })
                    }
                }
            }

            item {
                if (!receiverRole) {
                    Spacer(Modifier.height(24.dp))
                    SectionCaption("消息")
                    Spacer(Modifier.height(8.dp))
                    GlassCard(padding = PaddingValues(horizontal = 16.dp, vertical = 6.dp)) {
                        SurfaceRow(onClick = { showDeviceTag = true }) {
                            Box(
                                Modifier
                                    .size(34.dp)
                                    .clip(RoundedCornerShape(11.dp))
                                    .background(fillColor()),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Rounded.Smartphone,
                                    contentDescription = null,
                                    tint = accentColor(),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text("附带设备信息", style = MaterialTheme.typography.bodyLarge)
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    "在转发消息末尾附上这台备用机的信息",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Text(
                                if (deviceTag.enabled) "已开启" else "未开启",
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
                        Hairline(start = 46.dp)
                        SurfaceRow(onClick = { showRemoteReply = true }) {
                            Box(
                                Modifier
                                    .size(34.dp)
                                    .clip(RoundedCornerShape(11.dp))
                                    .background(fillColor()),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Rounded.Reply,
                                    contentDescription = null,
                                    tint = accentColor(),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text("远程回复", style = MaterialTheme.typography.bodyLarge)
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    "在接收端直接回复已转发的消息",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Text(
                                if (remoteReply) "已开启" else "未开启",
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
                }
            }

            item {
                Spacer(Modifier.height(24.dp))
                SectionCaption("帮助")
                Spacer(Modifier.height(8.dp))
                GlassCard(padding = PaddingValues(horizontal = 16.dp, vertical = 6.dp)) {
                    SurfaceRow(onClick = { showFaq = true }) {
                        Box(
                            Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(11.dp))
                                .background(fillColor()),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Rounded.HelpOutline,
                                contentDescription = null,
                                tint = accentColor(),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text("常见问题解答", style = MaterialTheme.typography.bodyLarge)
                            Spacer(Modifier.height(2.dp))
                            Text(
                                "转发失败、收不到通知、后台掉线等常见情况",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Icon(
                            Icons.Rounded.ChevronRight,
                            contentDescription = null,
                            tint = mutedTextColor().copy(alpha = 0.6f),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            item {
                Spacer(Modifier.height(24.dp))
                SectionCaption("快捷控制")
                Spacer(Modifier.height(8.dp))
                GlassCard(padding = PaddingValues(horizontal = 16.dp, vertical = 6.dp)) {
                    QuickControlRow(Icons.Rounded.Widgets, "添加桌面小组件", "2×1 / 4×1 / 4×2") {
                        val message = if (QuickControlCenter.requestPinWidget(context)) {
                            "请在桌面确认添加小组件"
                        } else {
                            "请长按桌面空白处 → 小组件 → AirBridge 快捷控制"
                        }
                        Toast.makeText(context, AppLanguage.translate(message), Toast.LENGTH_LONG).show()
                    }
                    Hairline(start = 46.dp)
                    QuickControlRow(Icons.Rounded.Bolt, "添加监听磁贴", "通知栏快捷开关") {
                        val message = QuickControlCenter.requestTile(context, QuickTileKind.LISTENING)
                        Toast.makeText(context, AppLanguage.translate(message), Toast.LENGTH_LONG).show()
                    }
                    Hairline(start = 46.dp)
                    QuickControlRow(Icons.Rounded.NotificationsActive, "添加暂停 / 接收磁贴", "通知栏快捷开关") {
                        val message = QuickControlCenter.requestTile(context, QuickTileKind.ACTIVE)
                        Toast.makeText(context, AppLanguage.translate(message), Toast.LENGTH_LONG).show()
                    }
                }
                Text(
                    "桌面小组件会自动适配发送端或接收端，支持 2×1、4×1、4×2 等尺寸，长按可调整大小；磁贴可在下拉控制中心 → 编辑里添加（Android 13+ 也可以点上面直接添加）。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 8.dp)
                )
            }

            item {
                Spacer(Modifier.height(24.dp))
                SectionCaption("引导与重置")
                Spacer(Modifier.height(8.dp))
                GlassCard(padding = PaddingValues(horizontal = 16.dp, vertical = 6.dp)) {
                    SurfaceRow(onClick = { onReplayGuide() }) {
                        Box(
                            Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(11.dp))
                                .background(fillColor()),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Rounded.Refresh,
                                contentDescription = null,
                                tint = accentColor(),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text("重走引导", style = MaterialTheme.typography.bodyLarge)
                            Spacer(Modifier.height(2.dp))
                            Text(
                                "重新选择发送端或接收端，并重新检查各项配置。",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Icon(
                            Icons.Rounded.ChevronRight,
                            contentDescription = null,
                            tint = mutedTextColor().copy(alpha = 0.6f),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Hairline(start = 46.dp)
                    SurfaceRow(onClick = { showReset = true }) {
                        Box(
                            Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(11.dp))
                                .background(SystemRed.copy(alpha = 0.10f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Rounded.RestartAlt,
                                contentDescription = null,
                                tint = SystemRed,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text("恢复出厂设置", style = MaterialTheme.typography.bodyLarge)
                            Spacer(Modifier.height(2.dp))
                            Text(
                                "清除所有设置、记录与权限，并重新进入首次引导",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Icon(
                            Icons.Rounded.ChevronRight,
                            contentDescription = null,
                            tint = mutedTextColor().copy(alpha = 0.6f),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            item {
                Spacer(Modifier.height(24.dp))
                SectionCaption("版本")
                Spacer(Modifier.height(8.dp))
                GlassCard {
                    InfoRow("当前版本", "v${BuildConfig.VERSION_NAME}（${BuildConfig.VERSION_CODE}）")
                    InfoRow("包名", BuildConfig.APPLICATION_ID)

                    Spacer(Modifier.height(14.dp))
                    GlassButton(
                        text = if (checking) "正在检查…" else "检查更新",
                        onClick = {
                            if (checking) return@GlassButton
                            checking = true
                            updateResult = null
                            scope.launch {
                                val result = UpdateChecker.check()
                                checking = false
                                updateResult = result
                                if (result is UpdateResult.Available) releaseSheet = result.release
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        enabled = !checking,
                        icon = Icons.Rounded.SystemUpdate
                    )

                    when (val result = updateResult) {
                        is UpdateResult.UpToDate -> {
                            Spacer(Modifier.height(10.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Rounded.CheckCircle,
                                    contentDescription = null,
                                    tint = SystemGreen,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    "已是最新版本",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SystemGreen
                                )
                            }
                        }

                        is UpdateResult.Failed -> {
                            Spacer(Modifier.height(10.dp))
                            Text(
                                "检查失败：${result.message}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                "打开官网手动下载",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier
                                    .bounceClick { uriHandler.openUri(UpdateChecker.sitePage) }
                                    .padding(vertical = 4.dp)
                            )
                        }

                        is UpdateResult.Available -> {
                            Spacer(Modifier.height(10.dp))
                            Text(
                                "发现新版本 ${result.release.version}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier
                                    .bounceClick { releaseSheet = result.release }
                                    .padding(vertical = 4.dp)
                            )
                        }

                        null -> Unit
                    }

                    Spacer(Modifier.height(8.dp))
                    Hairline(start = 32.dp)
                    SurfaceRow(onClick = { showHistory = true }) {
                        Icon(
                            Icons.Rounded.History,
                            contentDescription = null,
                            tint = accentColor(),
                            modifier = Modifier.size(19.dp)
                        )
                        Spacer(Modifier.width(13.dp))
                        Column(Modifier.weight(1f)) {
                            Text("历史更新日志", style = MaterialTheme.typography.bodyLarge)
                            Text(
                                "查看最近三个版本的更新内容",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Icon(
                            Icons.Rounded.ChevronRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            item {
                Spacer(Modifier.height(24.dp))
                SectionCaption("作者")
                Spacer(Modifier.height(8.dp))
                GlassCard(padding = PaddingValues(horizontal = 16.dp, vertical = 14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier
                                .size(46.dp)
                                .clip(CircleShape)
                                .background(fillColor()),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                "M",
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text("mixsad", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "AirBridge 的作者，独立开发者",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    LinkRow(Icons.Rounded.AccountCircle, "GitHub 主页", FeedbackSender.AUTHOR_GITHUB, uriHandler)
                    Hairline(start = 32.dp)
                    LinkRow(Icons.Rounded.Code, "源码仓库", FeedbackSender.REPO_URL, uriHandler)
                    Hairline(start = 32.dp)
                    LinkRow(Icons.Rounded.BugReport, "问题反馈", FeedbackSender.ISSUES_URL, uriHandler)
                    Hairline(start = 32.dp)
                    TipToggleRow(expanded = showTip) { showTip = !showTip }
                    AnimatedVisibility(
                        visible = showTip,
                        enter = expandVertically(tween(160)) + fadeIn(tween(120)),
                        exit = shrinkVertically(tween(130)) + fadeOut(tween(90))
                    ) {
                        TipPanel()
                    }
                }
            }

            item {
                Spacer(Modifier.height(24.dp))
                SectionCaption("许可与隐私")
                Spacer(Modifier.height(8.dp))
                GlassCard(padding = PaddingValues(horizontal = 16.dp, vertical = 14.dp)) {
                    SurfaceRow(onClick = { uriHandler.openUri(FeedbackSender.LICENSE_URL) }) {
                        Icon(
                            Icons.Rounded.Shield,
                            contentDescription = null,
                            tint = accentColor(),
                            modifier = Modifier.size(19.dp)
                        )
                        Spacer(Modifier.width(13.dp))
                        Column(Modifier.weight(1f)) {
                            Text("PolyForm Noncommercial 1.0.0", style = MaterialTheme.typography.bodyLarge)
                            Text(
                                "非商业用途免费使用、修改和分发",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Icon(
                            Icons.AutoMirrored.Rounded.OpenInNew,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Spacer(Modifier.height(6.dp))

                    PrivacyLine("不埋点、不收集账号，不上传短信或通知内容。")
                    PrivacyLine("消息只发往你自己配置的推送通道。")
                    PrivacyLine("接收端只订阅你填写的 ntfy 主题。")
                    PrivacyLine("本机发送记录与接收记录 30 天后自动清理。")
                    PrivacyLine("只有你点「发送」时，反馈内容才会提交。")
                }
            }

            item {
                Spacer(Modifier.height(24.dp))
                SectionCaption("期望功能")
                Spacer(Modifier.height(8.dp))
                GlassCard {
                    Text(
                        "想要什么功能，直接写在这里",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Spacer(Modifier.height(12.dp))

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        GlassChip(
                            text = "期望功能",
                            selected = feedbackKind == FeedbackSender.KIND_FEATURE,
                            onClick = { feedbackKind = FeedbackSender.KIND_FEATURE }
                        )
                        GlassChip(
                            text = "定制 App",
                            selected = feedbackKind == FeedbackSender.KIND_APP,
                            onClick = { feedbackKind = FeedbackSender.KIND_APP }
                        )
                    }

                    Spacer(Modifier.height(14.dp))
                    GlassTextField(
                        value = feedbackText,
                        onValueChange = { if (it.length <= FEEDBACK_MAX) feedbackText = it },
                        label = "想要什么",
                        hint = "例如：希望规则支持按联系人分组",
                        singleLine = false
                    )
                    Text(
                        "${feedbackText.length} / $FEEDBACK_MAX",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.End,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp)
                    )

                    Spacer(Modifier.height(8.dp))
                    GlassTextField(
                        value = feedbackContact,
                        onValueChange = { if (it.length <= CONTACT_MAX) feedbackContact = it },
                        label = "联系方式（可选）",
                        hint = "邮箱或微信，方便追问"
                    )

                    Spacer(Modifier.height(12.dp))
                    Text(
                        "会附带 App 版本、机型和系统版本，不含短信或通知内容。每小时最多 2 条，24 小时最多 4 条。",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    if (!feedbackConfigured) {
                        Spacer(Modifier.height(10.dp))
                        TipRow("反馈服务还没配置。可以先用「用邮件发送」，正文会自动填好。")
                    }

                    Spacer(Modifier.height(16.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        GlassButton(
                            text = if (sending) "发送中…" else "发送",
                            onClick = {
                                if (sending) return@GlassButton
                                val draft = FeedbackSender.Draft(
                                    kind = feedbackKind,
                                    content = feedbackText,
                                    contact = feedbackContact
                                )
                                sending = true
                                feedbackMessage = null
                                scope.launch {
                                    when (val result = FeedbackSender.send(AppGraph.settings.installId(), draft)) {
                                        is FeedbackResult.Sent -> {
                                            feedbackOk = true
                                            feedbackMessage = "已发送，谢谢。"
                                            feedbackText = ""
                                            feedbackContact = ""
                                        }

                                        is FeedbackResult.Failed -> {
                                            feedbackOk = false
                                            feedbackMessage = "发送失败：${result.message}"
                                        }
                                    }
                                    sending = false
                                }
                            },
                            modifier = Modifier.weight(1f),
                            enabled = !sending && feedbackText.isNotBlank() && feedbackConfigured
                        )
                        GlassButton(
                            text = "用邮件发送",
                            onClick = {
                                val draft = FeedbackSender.Draft(
                                    kind = feedbackKind,
                                    content = feedbackText.ifBlank { "（还没写内容）" },
                                    contact = feedbackContact
                                )
                                val intent = Intent(
                                    Intent.ACTION_SENDTO,
                                    Uri.parse(FeedbackSender.mailtoUri(draft))
                                )
                                val opened = runCatching { context.startActivity(intent) }.isSuccess
                                feedbackOk = opened
                                feedbackMessage = if (opened) {
                                    "已打开邮件 App，点发送即可。"
                                } else {
                                    "没有找到邮件 App，请手动发到 ${FeedbackSender.AUTHOR_EMAIL}"
                                }
                            },
                            modifier = Modifier.weight(1f),
                            primary = false
                        )
                    }

                    feedbackMessage?.let { message ->
                        Spacer(Modifier.height(10.dp))
                        Text(
                            message,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (feedbackOk) SystemGreen else MaterialTheme.colorScheme.error
                        )
                    }
                }
            }

            item {
                Spacer(Modifier.height(24.dp))
                Text(
                    "AirBridge v${BuildConfig.VERSION_NAME}　PolyForm Noncommercial 1.0.0",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }

    releaseSheet?.let { release ->
        ReleaseSheet(release, onDismiss = { releaseSheet = null })
    }

    if (showHistory) {
        ChangelogHistorySheet { showHistory = false }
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

    if (showFaq) {
        FaqSheet { showFaq = false }
    }

    if (showReset) {
        ResetSheet(
            onConfirm = {
                showReset = false
                val cleared = AppReset.clearAll(context)
                if (!cleared) {
                    Toast.makeText(
                        context,
                        AppLanguage.translate("自动清除失败，请在系统设置里清除 AirBridge 的数据。"),
                        Toast.LENGTH_LONG
                    ).show()
                    Perms.openAppDetails(context)
                }
            },
            onDismiss = { showReset = false }
        )
    }

    if (showDeviceTag) {
        com.airbridge.relay.ui.DeviceTagSheet(revision) { showDeviceTag = false }
    }
    if (showRemoteReply) {
        com.airbridge.relay.ui.RemoteReplySheet(revision) { showRemoteReply = false }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ResetSheet(onConfirm: () -> Unit, onDismiss: () -> Unit) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = sheetColor(),
        shape = SheetShape,
        dragHandle = { BottomSheetDefaults.DragHandle() }
    ) {
        SettingsSheetBody(
            title = "恢复出厂设置",
            subtitle = "用于排查异常；清除后应用会退出，重新打开即进入首次引导。",
            onBack = onDismiss
        ) {
            Spacer(Modifier.height(16.dp))
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(fillColor().copy(alpha = 0.7f))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ResetPoint("会清除所有设置、通道、规则、呼叫转移、发送/接收记录和后台引导确认，并停止服务、断开 ntfy。")
                ResetPoint("会撤销已授予的运行时权限并清除通知；应用退出后重新打开，可直接重走首次引导。")
                ResetPoint("通知使用权、电池优化等系统特殊权限如果仍然保留，请到系统设置 → 应用 → AirBridge 中手动关闭。")
            }
            Spacer(Modifier.height(18.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                GlassButton(
                    text = "取消",
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f),
                    primary = false
                )
                GlassButton(
                    text = "清除并退出",
                    onClick = onConfirm,
                    modifier = Modifier.weight(1f),
                    danger = true,
                    icon = Icons.Rounded.RestartAlt
                )
            }
        }
    }
}

@Composable
private fun ResetPoint(text: String) {
    Row(verticalAlignment = Alignment.Top) {
        Box(
            Modifier
                .padding(top = 6.dp)
                .size(5.dp)
                .clip(CircleShape)
                .background(SystemRed.copy(alpha = 0.7f))
        )
        Spacer(Modifier.width(9.dp))
        Text(
            text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun QuickControlRow(icon: ImageVector, title: String, detail: String, onClick: () -> Unit) {
    SurfaceRow(onClick = onClick) {
        Box(
            Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(fillColor()),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = accentColor(),
                modifier = Modifier.size(18.dp)
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Spacer(Modifier.height(2.dp))
            Text(
                detail,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(Modifier.width(8.dp))
        Icon(
            Icons.Rounded.ChevronRight,
            contentDescription = null,
            tint = mutedTextColor().copy(alpha = 0.6f),
            modifier = Modifier.size(18.dp)
        )
    }
}

@Composable
internal fun SubpageList(
    title: String,
    onBack: () -> Unit,
    padding: PaddingValues,
    content: androidx.compose.foundation.lazy.LazyListScope.() -> Unit
) {
    Column(Modifier.fillMaxSize().padding(padding).imePadding()) {
        Box(Modifier.padding(start = 22.dp, end = 22.dp, top = 10.dp, bottom = 4.dp)) {
            SubpageHeader(title, onBack)
        }
        LazyColumn(
            modifier = Modifier.fillMaxWidth().weight(1f),
            contentPadding = PaddingValues(start = 22.dp, end = 22.dp, bottom = 32.dp),
            content = content
        )
    }
}

@Composable
private fun ThemeSegment(current: ThemeMode, onSelect: (ThemeMode) -> Unit) {
    val options = listOf(
        ThemeMode.SYSTEM to "跟随系统",
        ThemeMode.LIGHT to "浅色",
        ThemeMode.DARK to "深色"
    )
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(fillColor())
            .padding(2.dp)
    ) {
        options.forEach { (mode, label) ->
            val selected = mode == current
            val selectedFill by animateColorAsState(
                targetValue = if (selected) (themeMix(Color.White, Color(0xFF636366))) else Color.Transparent,
                animationSpec = tween(110),
                label = "segmentFill"
            )
            val textColor by animateColorAsState(
                targetValue = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                animationSpec = tween(110),
                label = "segmentText"
            )
            val selectedScale by animateFloatAsState(
                targetValue = if (selected) 1f else 0.97f,
                animationSpec = spring(dampingRatio = 0.8f, stiffness = 950f),
                label = "segmentScale"
            )
            Box(
                Modifier
                    .weight(1f)
                    .graphicsLayer {
                        scaleX = selectedScale
                        scaleY = selectedScale
                    }
                    .bounceClick { onSelect(mode) }
                    .clip(RoundedCornerShape(10.dp))
                    .background(selectedFill)
                    .padding(vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    label,
                    style = MaterialTheme.typography.labelMedium,
                    color = textColor
                )
            }
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun LinkRow(icon: ImageVector, label: String, url: String, uriHandler: UriHandler) {
    SurfaceRow(onClick = { uriHandler.openUri(url) }) {
        Icon(icon, contentDescription = null, tint = accentColor(), modifier = Modifier.size(19.dp))
        Spacer(Modifier.width(13.dp))
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Icon(
            Icons.Rounded.ChevronRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
            modifier = Modifier.size(18.dp)
        )
    }
}

@Composable
private fun PrivacyLine(text: String) {
    Row(
        Modifier.padding(vertical = 3.dp),
        verticalAlignment = Alignment.Top
    ) {
        Icon(
            Icons.Rounded.CheckCircle,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f),
            modifier = Modifier
                .padding(top = 2.dp)
                .size(13.dp)
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/** 作者卡片里的折叠入口：默认收起，点开显示赞赏码。 */
@Composable
private fun TipToggleRow(expanded: Boolean, onToggle: () -> Unit) {
    val rotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = tween(150),
        label = "tipChevron"
    )
    SurfaceRow(onClick = onToggle) {
        Icon(
            Icons.Rounded.FavoriteBorder,
            contentDescription = null,
            tint = accentColor(),
            modifier = Modifier.size(19.dp)
        )
        Spacer(Modifier.width(13.dp))
        Text("打赏作者", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Icon(
            Icons.Rounded.ExpandMore,
            contentDescription = if (expanded) "收起" else "展开",
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
            modifier = Modifier
                .size(20.dp)
                .rotate(rotation)
        )
    }
}

@Composable
private fun TipPanel() {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(top = 2.dp, bottom = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            "如果软件能帮助到你，或者觉得还不错的话，可以给作者一点支持，感激不尽。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(14.dp))
        Box(
            Modifier
                .clip(RoundedCornerShape(18.dp))
                .background(Color.White)
                .border(0.5.dp, hairlineColor(), RoundedCornerShape(18.dp))
                .padding(12.dp)
        ) {
            Image(
                painter = painterResource(R.drawable.tip_wechat),
                contentDescription = "微信赞赏码",
                modifier = Modifier.size(196.dp)
            )
        }
        Spacer(Modifier.height(10.dp))
        Text(
            "打开微信扫一扫，扫描上方赞赏码",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReleaseSheet(release: ReleaseInfo, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val resumeTick = rememberResumeTick()
    val downloadState by UpdateDownloader.state.collectAsStateWithLifecycle()
    val state = downloadState.takeIf { it.versionOrNull() == release.version } ?: UpdateDownloadState.Idle
    val canInstall = remember(resumeTick) { UpdateDownloader.canInstall(context) }
    var installError by remember { mutableStateOf<String?>(null) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val notes = remember(release.notes) { parseReleaseNotes(release.notes.take(4_000), compact = true) }
    val subtitle = if (release.name.contains(release.version)) {
        "更新日志"
    } else {
        "v${release.version} · 更新日志"
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = sheetColor(),
        shape = SheetShape,
        dragHandle = { BottomSheetDefaults.DragHandle() }
    ) {
        SettingsSheetBody(
            title = release.name,
            subtitle = subtitle,
            onBack = onDismiss
        ) {

            Spacer(Modifier.height(16.dp))
            Hairline()
            Spacer(Modifier.height(14.dp))

            if (notes.isEmpty()) {
                Text(
                    "这个版本没有写更新说明。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.revealOnEnter(1)
                )
            } else {
                ReleaseNotes(
                    blocks = notes,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 380.dp)
                        .revealOnEnter(1)
                        .verticalScroll(rememberScrollState())
                )
            }

            Spacer(Modifier.height(20.dp))
            Column(Modifier.revealOnEnter(2)) {
            when (state) {
                is UpdateDownloadState.Idle -> {
                    GlassButton(
                        text = "下载并安装",
                        onClick = { UpdateDownloader.download(context, release) },
                        modifier = Modifier.fillMaxWidth(),
                        icon = Icons.Rounded.SystemUpdate
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "从官网直接下载，完成后校验签名再安装",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.fillMaxWidth(),
                        textAlign = TextAlign.Center
                    )
                }

                is UpdateDownloadState.Downloading -> {
                    val fraction = state.fraction
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "正在下载 v${state.version}",
                            style = MaterialTheme.typography.titleSmall,
                            modifier = Modifier.weight(1f)
                        )
                        fraction?.let { value ->
                            Text(
                                "${(value * 100).toInt()}%",
                                style = MaterialTheme.typography.titleSmall,
                                color = accentColor()
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(fillColor())
                    ) {
                        Box(
                            Modifier
                                .fillMaxWidth(fraction ?: 0f)
                                .height(6.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(accentColor())
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        if (state.total > 0) {
                            "${formatUpdateSize(state.downloaded)} / ${formatUpdateSize(state.total)}"
                        } else {
                            "已下载 ${formatUpdateSize(state.downloaded)}"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(14.dp))
                    GlassButton(
                        text = "取消下载",
                        onClick = { UpdateDownloader.cancel() },
                        modifier = Modifier.fillMaxWidth(),
                        primary = false
                    )
                }

                is UpdateDownloadState.Verifying -> {
                    Text(
                        "下载完成，正在校验安装包…",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.fillMaxWidth(),
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(10.dp))
                }

                is UpdateDownloadState.Ready -> {
                    installError?.let { error ->
                        Text(
                            "打开安装器失败：$error",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.fillMaxWidth(),
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(10.dp))
                    }
                    if (!canInstall) {
                        Text(
                            "系统需要你允许 AirBridge 安装未知应用；授权后返回这里点「立即安装」。",
                            style = MaterialTheme.typography.bodySmall,
                            color = SystemOrange,
                            modifier = Modifier.fillMaxWidth(),
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(12.dp))
                    }
                    GlassButton(
                        text = if (canInstall) "立即安装 v${state.version}" else "去允许安装",
                        onClick = {
                            installError = null
                            if (canInstall) {
                                val error = UpdateDownloader.install(context, state)
                                if (error != null) installError = error
                            } else {
                                UpdateDownloader.openInstallSettings(context)
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "安装包已通过签名校验 · 系统会弹出安装确认",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.fillMaxWidth(),
                        textAlign = TextAlign.Center
                    )
                }

                is UpdateDownloadState.Failed -> {
                    Text(
                        "下载失败：${state.message}",
                        style = MaterialTheme.typography.bodySmall,
                        color = SystemOrange,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(12.dp))
                    GlassButton(
                        text = "重新下载",
                        onClick = { UpdateDownloader.download(context, release) },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "打开官网手动下载",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .bounceClick { uriHandler.openUri(UpdateChecker.sitePage) }
                            .padding(vertical = 8.dp),
                        textAlign = TextAlign.Center
                    )
                }
            }
            }
        }
    }
}

private fun UpdateDownloadState.versionOrNull(): String? = when (this) {
    is UpdateDownloadState.Idle -> null
    is UpdateDownloadState.Downloading -> version
    is UpdateDownloadState.Verifying -> version
    is UpdateDownloadState.Ready -> version
    is UpdateDownloadState.Failed -> version
}

private fun formatUpdateSize(bytes: Long): String = when {
    bytes < 0 -> "未知大小"
    bytes < 1024 -> "$bytes B"
    bytes < 1024 * 1024 -> String.format(Locale.getDefault(), "%.1f KB", bytes / 1024.0)
    bytes < 1024L * 1024 * 1024 -> String.format(Locale.getDefault(), "%.1f MB", bytes / 1024.0 / 1024.0)
    else -> String.format(Locale.getDefault(), "%.2f GB", bytes / 1024.0 / 1024.0 / 1024.0)
}

/** 更新日志里的一个排版块。 */
internal sealed interface ReleaseBlock {
    data class Heading(val text: String) : ReleaseBlock
    data class Bullet(val text: String) : ReleaseBlock
    data class Paragraph(val text: String) : ReleaseBlock
}

private val RELEASE_BULLET = Regex("^[-*•]\\s+(.+)$")
private val RELEASE_RULE = Regex("^[-*_]{3,}$")
private val RELEASE_LINK = Regex("\\[([^\\]]+)]\\([^)]+\\)")

/** 手机端更新弹层最多展示的要点数，GitHub Release 里保留完整内容。 */
private const val COMPACT_BULLET_LIMIT = 4

/** 把 GitHub Release 的 Markdown 正文拆成标题、要点和段落，界面按块排版而不是一整段糊在一起。 */
internal fun parseReleaseNotes(raw: String, compact: Boolean = false): List<ReleaseBlock> {
    val blocks = mutableListOf<ReleaseBlock>()
    val paragraph = StringBuilder()

    fun flushParagraph() {
        val text = paragraph.toString().trim()
        if (text.isNotEmpty()) blocks += ReleaseBlock.Paragraph(text)
        paragraph.clear()
    }

    var inCode = false
    var skipSection = false
    for (original in raw.replace("\r\n", "\n").lines()) {
        val line = original.trim()
        val indented = original.startsWith(" ") || original.startsWith("\t")
        if (compact) {
            if (line.startsWith("#")) {
                val heading = line.trimStart('#').trim()
                skipSection = heading == "下载哪个文件" || heading == "其他" ||
                    heading.equals("Downloads", ignoreCase = true) || heading.equals("Other", ignoreCase = true)
                if (skipSection) {
                    flushParagraph()
                    continue
                }
            } else if (skipSection) {
                if (RELEASE_RULE.matches(line)) skipSection = false
                continue
            }
            // Markdown 表格在手机弹层里会挤成一团，直接跳过
            if (line.startsWith("|")) continue
        }
        when {
            line.startsWith("```") -> inCode = !inCode
            inCode -> {
                if (line.isNotEmpty()) {
                    if (paragraph.isNotEmpty()) paragraph.append('\n')
                    paragraph.append(original.trimEnd())
                }
            }
            line.isEmpty() -> flushParagraph()
            RELEASE_RULE.matches(line) -> flushParagraph()
            line.startsWith("#") -> {
                flushParagraph()
                val heading = line.trimStart('#').trim()
                if (heading.isNotEmpty()) blocks += ReleaseBlock.Heading(heading)
            }
            RELEASE_BULLET.matches(line) -> {
                flushParagraph()
                val text = RELEASE_BULLET.find(line)?.groupValues?.get(1)?.trim().orEmpty()
                if (text.isNotEmpty()) blocks += ReleaseBlock.Bullet(text)
            }
            // 缩进续行（列表项换行）接回上一条要点，不拆成独立段落
            indented && paragraph.isEmpty() && blocks.lastOrNull() is ReleaseBlock.Bullet -> {
                val last = blocks.removeAt(blocks.lastIndex) as ReleaseBlock.Bullet
                blocks += ReleaseBlock.Bullet("${last.text} $line")
            }
            else -> {
                if (paragraph.isNotEmpty()) paragraph.append(' ')
                paragraph.append(line)
            }
        }
    }
    flushParagraph()
    if (!compact) return blocks

    // 去掉没有要点的标题、限制要点总数，避免手机更新弹层太长
    val cleaned = mutableListOf<ReleaseBlock>()
    var used = 0
    var i = 0
    while (i < blocks.size) {
        val block = blocks[i]
        if (block is ReleaseBlock.Heading) {
            var j = i + 1
            val section = mutableListOf<ReleaseBlock>()
            while (j < blocks.size && blocks[j] !is ReleaseBlock.Heading) {
                section += blocks[j]
                j++
            }
            val kept = mutableListOf<ReleaseBlock>()
            var paragraphKept = false
            for (item in section) {
                when (item) {
                    is ReleaseBlock.Bullet -> if (used < COMPACT_BULLET_LIMIT) {
                        kept += item
                        used++
                    }
                    is ReleaseBlock.Paragraph -> if (!paragraphKept && kept.isEmpty() && section.none { it is ReleaseBlock.Bullet }) {
                        kept += item
                        paragraphKept = true
                    }
                    is ReleaseBlock.Heading -> Unit
                }
            }
            if (kept.isNotEmpty()) {
                cleaned += block
                cleaned += kept
            }
            i = j
        } else {
            if (block is ReleaseBlock.Bullet) {
                if (used < COMPACT_BULLET_LIMIT) {
                    cleaned += block
                    used++
                }
            } else if (block is ReleaseBlock.Paragraph && cleaned.isEmpty()) {
                cleaned += block
            }
            i++
        }
    }
    return cleaned
}

/** 处理 **加粗**、`代码` 和 [文字](链接)，其余按普通文本显示。 */
private fun releaseInline(raw: String): AnnotatedString {
    val text = RELEASE_LINK.replace(raw) { it.groupValues[1] }
    return buildAnnotatedString {
        var index = 0
        while (index < text.length) {
            when {
                text.startsWith("**", index) -> {
                    val end = text.indexOf("**", index + 2)
                    if (end > index + 2) {
                        withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) {
                            append(text.substring(index + 2, end))
                        }
                        index = end + 2
                    } else {
                        append(text[index])
                        index++
                    }
                }
                text.startsWith("`", index) -> {
                    val end = text.indexOf("`", index + 1)
                    if (end > index + 1) {
                        withStyle(SpanStyle(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Medium)) {
                            append(text.substring(index + 1, end))
                        }
                        index = end + 1
                    } else {
                        append(text[index])
                        index++
                    }
                }
                else -> {
                    append(text[index])
                    index++
                }
            }
        }
    }
}

@Composable
internal fun ReleaseNotes(blocks: List<ReleaseBlock>, modifier: Modifier = Modifier) {
    Column(modifier) {
        blocks.forEachIndexed { index, block ->
            val previous = blocks.getOrNull(index - 1)
            when (block) {
                is ReleaseBlock.Heading -> {
                    if (index > 0) Spacer(Modifier.height(18.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier
                                .width(3.dp)
                                .height(14.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(accentColor())
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(block.text, style = MaterialTheme.typography.titleSmall)
                    }
                    Spacer(Modifier.height(8.dp))
                }

                is ReleaseBlock.Bullet -> {
                    if (index > 0 && previous !is ReleaseBlock.Heading) {
                        Spacer(Modifier.height(if (previous is ReleaseBlock.Bullet) 9.dp else 10.dp))
                    }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                        Box(
                            Modifier
                                .padding(top = 8.dp)
                                .size(4.dp)
                                .clip(CircleShape)
                                .background(accentColor().copy(alpha = 0.75f))
                        )
                        Spacer(Modifier.width(11.dp))
                        Text(
                            releaseInline(block.text),
                            style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 23.sp),
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.88f)
                        )
                    }
                }

                is ReleaseBlock.Paragraph -> {
                    if (index > 0 && previous !is ReleaseBlock.Heading) {
                        Spacer(Modifier.height(10.dp))
                    }
                    Text(
                        releaseInline(block.text),
                        style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 23.sp),
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.88f)
                    )
                }
            }
        }
    }
}

private const val FEEDBACK_MAX = 1_000
private const val CONTACT_MAX = 120

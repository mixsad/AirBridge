package com.airbridge.relay.ui

import android.content.Intent
import android.net.Uri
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.airbridge.relay.BuildConfig
import com.airbridge.relay.core.AppGraph
import com.airbridge.relay.data.ThemeMode
import com.airbridge.relay.feedback.FeedbackResult
import com.airbridge.relay.feedback.FeedbackSender
import com.airbridge.relay.update.ReleaseInfo
import com.airbridge.relay.update.UpdateChecker
import com.airbridge.relay.update.UpdateResult
import kotlinx.coroutines.launch

/**
 * 设置页：外观、版本与更新、作者、许可与隐私、期望功能。
 *
 * 齿轮入口在状态页右上角，进入后隐藏底部标签栏，返回键回到原来的标签。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(revision: Long, onBack: () -> Unit) {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val scope = rememberCoroutineScope()

    val themeMode = remember(revision) { AppGraph.settings.themeMode }

    var checking by remember { mutableStateOf(false) }
    var updateResult by remember { mutableStateOf<UpdateResult?>(null) }
    var releaseSheet by remember { mutableStateOf<ReleaseInfo?>(null) }

    var feedbackKind by rememberSaveable { mutableStateOf(FeedbackSender.KIND_FEATURE) }
    var feedbackText by rememberSaveable { mutableStateOf("") }
    var feedbackContact by rememberSaveable { mutableStateOf("") }
    var sending by remember { mutableStateOf(false) }
    var feedbackMessage by remember { mutableStateOf<String?>(null) }
    var feedbackOk by remember { mutableStateOf(false) }
    val feedbackConfigured = remember { FeedbackSender.configured }

    GlassScaffold { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 30.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item { SettingsHeader(onBack) }

            item {
                EnterFade(0) {
                    GlassCard {
                        Text("外观", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "跟随系统时，随手机的深色模式自动切换。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(14.dp))
                        ThemeSegment(themeMode) { AppGraph.settings.updateThemeMode(it) }
                    }
                }
            }

            item {
                EnterFade(1) {
                    GlassCard {
                        Text("版本", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(10.dp))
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
                                    "手动打开 Release 页",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = SystemBlue,
                                    modifier = Modifier
                                        .bounceClick { uriHandler.openUri(UpdateChecker.releasesPage) }
                                        .padding(vertical = 3.dp)
                                )
                            }

                            is UpdateResult.Available -> {
                                Spacer(Modifier.height(10.dp))
                                Text(
                                    "发现新版本 ${result.release.version}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SystemBlue,
                                    modifier = Modifier
                                        .bounceClick { releaseSheet = result.release }
                                        .padding(vertical = 3.dp)
                                )
                            }

                            null -> Unit
                        }
                    }
                }
            }

            item {
                EnterFade(2) {
                    GlassCard {
                        Text("作者", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(12.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                Modifier
                                    .size(52.dp)
                                    .clip(CircleShape)
                                    .background(Brush.linearGradient(listOf(SystemBlue, SystemCyan))),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    "M",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = Color.White
                                )
                            }
                            Spacer(Modifier.width(14.dp))
                            Column(Modifier.weight(1f)) {
                                Text("mixsad", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "AirBridge 的作者 · 独立开发者",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Spacer(Modifier.height(14.dp))
                        LinkRow(Icons.Rounded.AccountCircle, "GitHub 主页", FeedbackSender.AUTHOR_GITHUB, uriHandler)
                        Spacer(Modifier.height(8.dp))
                        LinkRow(Icons.Rounded.Code, "源码仓库", FeedbackSender.REPO_URL, uriHandler)
                        Spacer(Modifier.height(8.dp))
                        LinkRow(Icons.Rounded.BugReport, "问题反馈", FeedbackSender.ISSUES_URL, uriHandler)
                    }
                }
            }

            item {
                EnterFade(3) {
                    GlassCard {
                        Text("许可与隐私", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(10.dp))
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .bounceClick { uriHandler.openUri(FeedbackSender.LICENSE_URL) }
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text("PolyForm Noncommercial 1.0.0", style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    "非商业用途免费使用、修改和分发；禁止商用",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Icon(
                                Icons.AutoMirrored.Rounded.OpenInNew,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }

                        Spacer(Modifier.height(8.dp))
                        PrivacyLine("不埋点、不收集账号，不上传短信或通知内容。")
                        PrivacyLine("消息只发往你自己配置的推送通道。")
                        PrivacyLine("接收端只订阅你填写的 ntfy 主题。")
                        PrivacyLine("本机发送记录与接收记录 30 天后自动清理。")
                        PrivacyLine("只有你点「发送」时，反馈内容才会提交。")
                    }
                }
            }

            item {
                EnterFade(4) {
                    GlassCard {
                        Text("期望功能", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "想要什么功能，或者想让我帮你做一个 App，都可以写在这里。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(12.dp))

                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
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

                        Spacer(Modifier.height(12.dp))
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

                        Spacer(Modifier.height(6.dp))
                        GlassTextField(
                            value = feedbackContact,
                            onValueChange = { if (it.length <= CONTACT_MAX) feedbackContact = it },
                            label = "联系方式（可选）",
                            hint = "邮箱或微信，方便追问"
                        )

                        Spacer(Modifier.height(10.dp))
                        Text(
                            "会附带 App 版本、机型和系统版本，用于定位问题；不会包含任何短信或通知内容。",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "发送限制：每小时最多 2 条，24 小时最多 4 条。",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        if (!feedbackConfigured) {
                            Spacer(Modifier.height(10.dp))
                            TipRow("反馈服务还没配置。可以先用「用邮件发送」，正文会自动填好。")
                        }

                        Spacer(Modifier.height(14.dp))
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
            }

            item {
                Spacer(Modifier.height(4.dp))
                Text(
                    "AirBridge v${BuildConfig.VERSION_NAME} · PolyForm Noncommercial 1.0.0",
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
}

@Composable
private fun SettingsHeader(onBack: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(top = 4.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .size(42.dp)
                .clip(CircleShape)
                .background(
                    if (isAppDark()) Color.White.copy(0.12f) else Color.White.copy(0.74f)
                )
                .border(
                    1.dp,
                    if (isAppDark()) Color.White.copy(0.22f) else Color.White.copy(0.9f),
                    CircleShape
                )
                .bounceClick { onBack() },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = "返回",
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(20.dp)
            )
        }
        Spacer(Modifier.width(12.dp))
        Column {
            Text("设置", style = MaterialTheme.typography.titleLarge)
            Text(
                "外观、更新、关于与反馈",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun ThemeSegment(current: ThemeMode, onSelect: (ThemeMode) -> Unit) {
    val dark = isAppDark()
    val options = listOf(
        ThemeMode.SYSTEM to "跟随系统",
        ThemeMode.LIGHT to "浅色",
        ThemeMode.DARK to "深色"
    )
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(if (dark) Color.White.copy(0.08f) else Color.Black.copy(0.05f))
            .padding(3.dp)
    ) {
        options.forEach { (mode, label) ->
            val selected = mode == current
            Box(
                Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(11.dp))
                    .then(
                        if (selected) {
                            Modifier.background(Brush.horizontalGradient(listOf(SystemBlue, SystemCyan)))
                        } else {
                            Modifier
                        }
                    )
                    .bounceClick { onSelect(mode) }
                    .padding(vertical = 9.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    label,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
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
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
private fun LinkRow(icon: ImageVector, label: String, url: String, uriHandler: androidx.compose.ui.platform.UriHandler) {
    GlassTile(onClick = { uriHandler.openUri(url) }) {
        Icon(icon, contentDescription = null, tint = SystemBlue, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(12.dp))
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Icon(
            Icons.Rounded.ChevronRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp)
        )
    }
}

@Composable
private fun PrivacyLine(text: String) {
    Row(Modifier.padding(vertical = 3.dp), verticalAlignment = Alignment.Top) {
        Text(
            "·",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReleaseSheet(release: ReleaseInfo, onDismiss: () -> Unit) {
    val uriHandler = LocalUriHandler.current
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = if (isAppDark()) {
            Color(0xFF1B2130).copy(alpha = 0.98f)
        } else {
            Color.White.copy(alpha = 0.98f)
        },
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        dragHandle = { BottomSheetDefaults.DragHandle() }
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .padding(bottom = 36.dp)
        ) {
            Text(release.name, style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(4.dp))
            Text(
                "v${release.version}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (release.notes.isNotBlank()) {
                Spacer(Modifier.height(14.dp))
                Text(release.notes.take(3_000), style = MaterialTheme.typography.bodyMedium)
            }
            Spacer(Modifier.height(18.dp))
            GlassButton(
                text = "去下载",
                onClick = { uriHandler.openUri(release.downloadUrl ?: release.pageUrl) },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(10.dp))
            Text(
                "在浏览器打开 Release 页",
                style = MaterialTheme.typography.labelMedium,
                color = SystemBlue,
                modifier = Modifier
                    .fillMaxWidth()
                    .bounceClick { uriHandler.openUri(release.pageUrl) }
                    .padding(vertical = 8.dp),
                textAlign = TextAlign.Center
            )
        }
    }
}

private const val FEEDBACK_MAX = 1_000
private const val CONTACT_MAX = 120

package com.airbridge.relay.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Sms
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.airbridge.relay.core.AppGraph
import com.airbridge.relay.data.Rules
import com.airbridge.relay.i18n.AppLanguage

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RulesScreen(revision: Long) {
    val context = LocalContext.current
    val rules = remember(revision) { AppGraph.settings.rules }
    val recentPackages = remember(revision) { AppGraph.settings.recentPackages }

    // 只跟随各自保存过的值，避免改其它规则时把还没保存的输入冲掉
    var smsIncludeText by rememberSaveable(rules.smsKeywordInclude) { mutableStateOf(rules.smsKeywordInclude.joinToString(", ")) }
    var smsExcludeText by rememberSaveable(rules.smsKeywordExclude) { mutableStateOf(rules.smsKeywordExclude.joinToString(", ")) }
    var notifyIncludeText by rememberSaveable(rules.notificationKeywordInclude) { mutableStateOf(rules.notificationKeywordInclude.joinToString(", ")) }
    var notifyExcludeText by rememberSaveable(rules.notificationKeywordExclude) { mutableStateOf(rules.notificationKeywordExclude.joinToString(", ")) }
    var dedupeText by rememberSaveable(rules.dedupeSeconds) { mutableStateOf(rules.dedupeSeconds.toString()) }
    var showPicker by rememberSaveable { mutableStateOf(false) }
    val whitelist = rules.notificationMode == Rules.MODE_WHITELIST
    var selectedOnly by rememberSaveable { mutableStateOf(false) }
    var newPackage by rememberSaveable { mutableStateOf("") }
    var showManual by remember { mutableStateOf(false) }
    val selected = remember(rules.notificationPackages) { rules.chosenPackages }
    val (apps, appListLoaded) = rememberRuleApps(selected, recentPackages, loadAll = showPicker && !selectedOnly)
    var expanded by rememberSaveable(rules.notificationMode, selected.isEmpty()) { mutableStateOf(false) }
    val preview = rememberPreviewRows(apps, selected, expanded)

    fun update(block: (Rules) -> Rules) = AppGraph.settings.updateRules(block)

    fun openPicker(onlySelected: Boolean) {
        selectedOnly = onlySelected
        showPicker = true
    }

    SignalList(
        modifier = Modifier
            .fillMaxSize()
            .imePadding()
    ) {
        item { PageHeader("规则") }

        item {
            Spacer(Modifier.height(22.dp))
            SectionCaption("通知来源")
            Spacer(Modifier.height(10.dp))
            NotificationModeControl(
                mode = rules.notificationMode,
                onSelect = { mode ->
                    if (mode == rules.notificationMode) return@NotificationModeControl
                    update {
                        it.copy(
                            notificationMode = mode,
                            // 切换后从干净名单开始：屏蔽模式默认隐藏系统界面，转发模式默认什么都不选
                            notificationPackages = if (mode == Rules.MODE_BLACKLIST) Rules.DEFAULT_PACKAGES else emptySet()
                        )
                    }
                }
            )

            Spacer(Modifier.height(10.dp))
            ActionLine(Icons.Outlined.Apps, if (whitelist) "选择要转发的 App" else "选择不转发的 App",
                "已选 ${selected.size}") { openPicker(false) }
        }

        selectedAppPreview(
            preview, selected.size, expanded,
            onExpand = { expanded = !expanded },
            onOpen = { openPicker(true) }
        )

        item("sms-filter") {
            Spacer(Modifier.height(24.dp))
            CaptionWithAction(title = "短信过滤", action = "保存") {
                android.widget.Toast.makeText(context, AppLanguage.translate("已保存"), android.widget.Toast.LENGTH_SHORT).show()
                update {
                    it.copy(
                        smsKeywordInclude = smsIncludeText.splitToKeywords(),
                        smsKeywordExclude = smsExcludeText.splitToKeywords()
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            GlassCard {
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Outlined.Sms, null, modifier = Modifier.size(21.dp), tint = mutedTextColor())
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text("只转发验证码短信", style = MaterialTheme.typography.bodyLarge)
                        Text(
                            "开启后只保留识别出验证码的短信，可在下方补充其它放行关键词",
                            style = MaterialTheme.typography.bodySmall,
                            color = mutedTextColor()
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    GlassSwitch(rules.smsOnlyVerification) { on ->
                        update { it.copy(smsOnlyVerification = on) }
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    "多个词用逗号分隔，留空表示不过滤。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(12.dp))
                GlassTextField(
                    value = smsIncludeText,
                    onValueChange = { smsIncludeText = it },
                    label = if (rules.smsOnlyVerification) "额外放行包含这些词的短信（可选）" else "只转发包含这些词的短信",
                    singleLine = false
                )
                Spacer(Modifier.height(10.dp))
                GlassTextField(
                    value = smsExcludeText,
                    onValueChange = { smsExcludeText = it },
                    label = "不转发包含这些词的短信",
                    singleLine = false
                )
                Spacer(Modifier.height(4.dp))
            }
        }

        item("notification-filter") {
            Spacer(Modifier.height(24.dp))
            CaptionWithAction(title = "应用通知过滤", action = "保存") {
                android.widget.Toast.makeText(context, AppLanguage.translate("已保存"), android.widget.Toast.LENGTH_SHORT).show()
                update {
                    it.copy(
                        notificationKeywordInclude = notifyIncludeText.splitToKeywords(),
                        notificationKeywordExclude = notifyExcludeText.splitToKeywords()
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            GlassCard {
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Outlined.Notifications, null, modifier = Modifier.size(21.dp), tint = mutedTextColor())
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text("按关键词过滤应用通知", style = MaterialTheme.typography.bodyLarge)
                        Text(
                            if (rules.notificationKeywordEnabled) {
                                "开启后只对应用通知生效，可在下方填写关键词"
                            } else {
                                "默认关闭，只按上方 App 名单转发，不受短信关键词影响"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = mutedTextColor()
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    GlassSwitch(rules.notificationKeywordEnabled) { on ->
                        update { it.copy(notificationKeywordEnabled = on) }
                    }
                }
                AnimatedVisibility(rules.notificationKeywordEnabled) {
                    Column {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "多个词用逗号分隔，留空表示不过滤。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(12.dp))
                        GlassTextField(
                            value = notifyIncludeText,
                            onValueChange = { notifyIncludeText = it },
                            label = "只转发包含这些词的应用通知",
                            singleLine = false
                        )
                        Spacer(Modifier.height(10.dp))
                        GlassTextField(
                            value = notifyExcludeText,
                            onValueChange = { notifyExcludeText = it },
                            label = "不转发包含这些词的应用通知",
                            singleLine = false
                        )
                        Spacer(Modifier.height(4.dp))
                    }
                }
            }
        }

        item("quiet-time") {
            Spacer(Modifier.height(20.dp))
            SectionCaption("免打扰时段")
            Spacer(Modifier.height(8.dp))
            GlassCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("启用", style = MaterialTheme.typography.bodyLarge)
                        Text(
                            "这段时间只推送验证码和来电",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    GlassSwitch(
                        checked = rules.quietHoursEnabled,
                        onCheckedChange = { on -> update { it.copy(quietHoursEnabled = on) } }
                    )
                }
                AnimatedVisibility(rules.quietHoursEnabled) {
                    Column {
                        QuietRepeatPicker(rules, ::update)
                        Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            GlassButton(
                                text = "开始 ${formatMinute(rules.quietStartMinute)}",
                                onClick = {
                                    pickTime(context, rules.quietStartMinute) { picked ->
                                        update { it.copy(quietStartMinute = picked) }
                                    }
                                },
                                primary = false,
                                modifier = Modifier.weight(1f)
                            )
                            GlassButton(
                                text = "结束 ${formatMinute(rules.quietEndMinute)}",
                                onClick = {
                                    pickTime(context, rules.quietEndMinute) { picked ->
                                        update { it.copy(quietEndMinute = picked) }
                                    }
                                },
                                primary = false,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }

        item("dedupe") {
            Spacer(Modifier.height(20.dp))
            CaptionWithAction(title = "去重", action = "保存") {
                val seconds = (dedupeText.toIntOrNull() ?: 0).coerceIn(0, 3600)
                dedupeText = seconds.toString()
                android.widget.Toast.makeText(context, AppLanguage.translate("已保存"), android.widget.Toast.LENGTH_SHORT).show()
                update { it.copy(dedupeSeconds = seconds) }
            }
            Spacer(Modifier.height(8.dp))
            GlassCard {
                Text(
                    "同一条消息在窗口期内只转发一次，长短信分段、重复广播都会被吃掉。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(12.dp))
                GlassTextField(
                    value = dedupeText,
                    onValueChange = { dedupeText = it.filter(Char::isDigit).take(4) },
                    label = "窗口期（秒）",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                )
            }
        }
    }
    if (showPicker) {
        var query by rememberSaveable { mutableStateOf("") }
        var searching by rememberSaveable { mutableStateOf(false) }
        val list = rememberLazyListState()
        val visible = remember(apps, query, selectedOnly, selected, appListLoaded) {
            if (!selectedOnly && !appListLoaded) emptyList()
            else apps.filterApps(if (selectedOnly) selected else null, query)
        }
        ModalBottomSheet(
            scrimColor = androidx.compose.ui.graphics.Color.Black.copy(alpha = .23f),
            dragHandle = { SheetHandle() }, onDismissRequest = { showPicker = false }, containerColor = sheetColor(),
            shape = SheetShape, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
            val typing = keyboardInset() > 0
            Column(signalSheetModifier().fillMaxWidth().fillMaxHeight().imePadding().padding(horizontal = 22.dp)) {
                if (!typing && !searching) {
                    Row(Modifier.heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(if (whitelist) "选择要转发的 App" else "选择不转发的 App",
                            style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                        if (selected.isNotEmpty()) Text("清空", color = accentColor(),
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.pressFade {
                                update { it.copy(notificationPackages = if (whitelist) emptySet() else Rules.DEFAULT_PACKAGES) }
                            }.padding(10.dp))
                    }
                    Spacer(Modifier.height(8.dp))
                }
                if (searching) {
                    val focus = remember { FocusRequester() }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val searchLabel = AppLanguage.translate("搜索应用")
                        GlassTextField(
                            value = query,
                            onValueChange = {
                                query = it
                                list.requestScrollToItem(0)
                            },
                            label = "",
                            hint = "应用名或包名",
                            modifier = Modifier.weight(1f).focusRequester(focus)
                                .semantics { contentDescription = searchLabel }
                        )
                        IconButton(onClick = {
                            searching = false
                            query = ""
                            list.requestScrollToItem(0)
                        }) {
                            Icon(Icons.Rounded.Close, AppLanguage.translate("取消"))
                        }
                    }
                    LaunchedEffect(focus) { focus.requestFocus() }
                } else if (!typing) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f)) {
                            Segment(listOf("全部", "已选 ${selected.size}"), if (selectedOnly) 1 else 0) { tab ->
                                if (selectedOnly != (tab == 1)) {
                                    selectedOnly = tab == 1
                                    list.requestScrollToItem(0)
                                }
                            }
                        }
                        Spacer(Modifier.width(6.dp))
                        IconButton(onClick = {
                            searching = true
                            list.requestScrollToItem(0)
                        }) {
                            Icon(Icons.Rounded.Search, AppLanguage.translate("搜索应用"))
                        }
                    }
                }
                LazyColumn(Modifier.weight(1f), state = list, contentPadding = PaddingValues(vertical = 6.dp)) {
                    if (!selectedOnly && !searching) item("manual") {
                        val arrowRotation by animateFloatAsState(
                            targetValue = if (showManual) 180f else 0f,
                            animationSpec = tween(150),
                            label = "manualChevron"
                        )
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .bounceClick { showManual = !showManual }
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "找不到某个 App？手动输入包名",
                                style = MaterialTheme.typography.labelMedium,
                                color = accentColor(),
                                modifier = Modifier.weight(1f)
                            )
                            Icon(
                                Icons.Rounded.ExpandMore,
                                contentDescription = if (showManual) "收起" else "展开",
                                tint = accentColor(),
                                modifier = Modifier
                                    .size(18.dp)
                                    .rotate(arrowRotation)
                            )
                        }
                        AnimatedVisibility(
                            visible = showManual,
                            enter = expandVertically(tween(160)) + fadeIn(tween(120)),
                            exit = shrinkVertically(tween(130)) + fadeOut(tween(90))
                        ) {
                            Column(Modifier.padding(top = 4.dp, bottom = 6.dp)) {
                                Row(verticalAlignment = Alignment.Bottom) {
                                    GlassTextField(
                                        value = newPackage,
                                        onValueChange = { newPackage = it },
                                        label = "应用包名",
                                        hint = "例如 com.tencent.mm",
                                        modifier = Modifier.weight(1f)
                                    )
                                    Spacer(Modifier.width(10.dp))
                                    SmallButton(
                                        text = "添加",
                                        onClick = {
                                            val pkg = newPackage.trim()
                                            if (pkg.isNotBlank()) {
                                                update {
                                                    val next = it.notificationPackages + pkg
                                                    it.copy(
                                                        notificationPackages = if (it.notificationMode == Rules.MODE_BLACKLIST) {
                                                            next + Rules.DEFAULT_PACKAGES
                                                        } else {
                                                            next
                                                        }
                                                    )
                                                }
                                                newPackage = ""
                                                showManual = false
                                            }
                                        },
                                        enabled = newPackage.isNotBlank()
                                    )
                                }
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    "收到过通知的 App 会自动出现在上面。",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                    if (visible.isEmpty()) item {
                        val message = when {
                            selectedOnly && selected.isEmpty() -> "已选 0"
                            !selectedOnly && !appListLoaded -> "正在读取已安装的应用…"
                            else -> "没有匹配的应用"
                        }
                        Text(message, style = MaterialTheme.typography.bodyMedium, color = mutedTextColor(),
                            modifier = Modifier.padding(vertical = 22.dp))
                    }
                    if (selectedOnly) {
                        items(visible, key = { "chosen-" + it.pkg }) { app ->
                            CheckedAppRow(app, Modifier.animateItem()) {
                                update { it.copy(notificationPackages = it.notificationPackages - app.pkg) }
                            }
                        }
                    } else {
                        items(visible.chunked(4), key = { group -> "all-" + group.first().pkg }) { group ->
                            InstalledAppGrid(group, selected, { pkg, on ->
                                update {
                                    val next = if (on) it.notificationPackages + pkg else it.notificationPackages - pkg
                                    it.copy(notificationPackages = if (whitelist) next else next + Rules.DEFAULT_PACKAGES)
                                }
                            })
                        }
                    }
                }
                if (!typing) GlassButton("完成", { showPicker = false }, Modifier.fillMaxWidth().padding(vertical = 12.dp))
            }
        }
    }
}

/** 分组标题 + 右侧保存文字按钮。 */
@Composable
private fun CaptionWithAction(title: String, action: String, onAction: () -> Unit) {
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        SectionCaption(title, modifier = Modifier.weight(1f))
        Text(
            action,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier
                .bounceClick(onClick = onAction)
                .padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

private fun String.splitToKeywords(): List<String> =
    split(',', '，').map { it.trim() }.filter { it.isNotBlank() }

package com.airbridge.relay.ui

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.airbridge.relay.core.AppGraph
import com.airbridge.relay.data.Rules

@Composable
fun RulesScreen(revision: Long) {
    val context = LocalContext.current
    val rules = remember(revision) { AppGraph.settings.rules }
    val recentPackages = remember(revision) { AppGraph.settings.recentPackages }

    // 只跟随各自保存过的值，避免改其它规则时把还没保存的输入冲掉
    var includeText by remember(rules.keywordInclude) { mutableStateOf(rules.keywordInclude.joinToString(", ")) }
    var excludeText by remember(rules.keywordExclude) { mutableStateOf(rules.keywordExclude.joinToString(", ")) }
    var dedupeText by remember(rules.dedupeSeconds) { mutableStateOf(rules.dedupeSeconds.toString()) }
    var newPackage by remember { mutableStateOf("") }

    fun update(block: (Rules) -> Rules) = AppGraph.settings.updateRules(block)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 22.dp, end = 22.dp, top = 10.dp, bottom = 32.dp)
    ) {
        item { PageHeader("规则") }

        item {
            Spacer(Modifier.height(22.dp))
            SectionCaption("通知来源")
            Spacer(Modifier.height(8.dp))
            GlassCard {
                Text(
                    if (rules.notificationMode == Rules.MODE_WHITELIST) {
                        "白名单：只转发下面勾选的 App。"
                    } else {
                        "黑名单：转发下面没勾选的 App。"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GlassChip(
                        text = "黑名单",
                        selected = rules.notificationMode == Rules.MODE_BLACKLIST,
                        onClick = { update { it.copy(notificationMode = Rules.MODE_BLACKLIST) } }
                    )
                    GlassChip(
                        text = "白名单",
                        selected = rules.notificationMode == Rules.MODE_WHITELIST,
                        onClick = { update { it.copy(notificationMode = Rules.MODE_WHITELIST) } }
                    )
                }

                Spacer(Modifier.height(10.dp))
                val packages = (rules.notificationPackages + recentPackages).sorted()
                packages.forEachIndexed { index, pkg ->
                    PackageRow(
                        pkg = pkg,
                        checked = pkg in rules.notificationPackages,
                        onChange = { on ->
                            update {
                                it.copy(
                                    notificationPackages = if (on) {
                                        it.notificationPackages + pkg
                                    } else {
                                        it.notificationPackages - pkg
                                    }
                                )
                            }
                        }
                    )
                    if (index < packages.lastIndex) Hairline(start = 34.dp)
                }
                if (packages.isNotEmpty()) Spacer(Modifier.height(6.dp))

                Row(verticalAlignment = Alignment.Bottom) {
                    GlassTextField(
                        value = newPackage,
                        onValueChange = { newPackage = it },
                        label = "手动添加包名",
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(10.dp))
                    SmallButton(
                        text = "添加",
                        onClick = {
                            val pkg = newPackage.trim()
                            if (pkg.isNotBlank()) {
                                update { it.copy(notificationPackages = it.notificationPackages + pkg) }
                                newPackage = ""
                            }
                        },
                        enabled = newPackage.isNotBlank()
                    )
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    "收到过通知的 App 会自动出现在上面。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        item {
            Spacer(Modifier.height(24.dp))
            CaptionWithAction(title = "关键词", action = "保存") {
                update {
                    it.copy(
                        keywordInclude = includeText.splitToKeywords(),
                        keywordExclude = excludeText.splitToKeywords()
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            GlassCard {
                Text(
                    "多个词用逗号分隔，留空表示不过滤。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(12.dp))
                GlassTextField(
                    value = includeText,
                    onValueChange = { includeText = it },
                    label = "只转发包含这些词的消息",
                    singleLine = false
                )
                Spacer(Modifier.height(10.dp))
                GlassTextField(
                    value = excludeText,
                    onValueChange = { excludeText = it },
                    label = "不转发包含这些词的消息",
                    singleLine = false
                )
            }
        }

        item {
            Spacer(Modifier.height(24.dp))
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
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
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

        item {
            Spacer(Modifier.height(24.dp))
            CaptionWithAction(title = "去重", action = "保存") {
                val seconds = dedupeText.toIntOrNull() ?: 0
                update { it.copy(dedupeSeconds = seconds.coerceIn(0, 3600)) }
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

@Composable
private fun PackageRow(pkg: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .rowPress { onChange(!checked) }
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val shape = RoundedCornerShape(6.dp)
        val accent = MaterialTheme.colorScheme.primary
        Box(
            Modifier
                .size(21.dp)
                .clip(shape)
                .background(if (checked) accent else Color.Transparent)
                .border(
                    width = 1.5.dp,
                    color = if (checked) accent else MaterialTheme.colorScheme.outline,
                    shape = shape
                ),
            contentAlignment = Alignment.Center
        ) {
            if (checked) {
                Icon(
                    Icons.Rounded.Check,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(14.dp)
                )
            }
        }
        Spacer(Modifier.width(13.dp))
        Text(pkg, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
    }
}

private fun String.splitToKeywords(): List<String> =
    split(',', '，').map { it.trim() }.filter { it.isNotBlank() }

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

    var includeText by remember(revision) { mutableStateOf(rules.keywordInclude.joinToString(", ")) }
    var excludeText by remember(revision) { mutableStateOf(rules.keywordExclude.joinToString(", ")) }
    var dedupeText by remember(revision) { mutableStateOf(rules.dedupeSeconds.toString()) }
    var newPackage by remember { mutableStateOf("") }

    fun update(block: (Rules) -> Rules) = AppGraph.settings.updateRules(block)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            GlassCard {
                Text("通知来源", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(6.dp))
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

                Spacer(Modifier.height(14.dp))
                (rules.notificationPackages + recentPackages).sorted().forEach { pkg ->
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
                }

                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    GlassTextField(
                        value = newPackage,
                        onValueChange = { newPackage = it },
                        label = "手动添加包名",
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(10.dp))
                    GlassButton(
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
                Spacer(Modifier.height(8.dp))
                Text(
                    "收到过通知的 App 会自动出现在上面的列表里。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        item {
            GlassCard {
                Text("关键词", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(6.dp))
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
                Spacer(Modifier.height(12.dp))
                GlassButton(
                    text = "保存关键词",
                    onClick = {
                        update {
                            it.copy(
                                keywordInclude = includeText.splitToKeywords(),
                                keywordExclude = excludeText.splitToKeywords()
                            )
                        }
                    },
                    icon = Icons.Rounded.Check
                )
            }
        }

        item {
            GlassCard {
                Text("免打扰时段", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(6.dp))
                Text(
                    "这段时间只推送验证码和来电，其他消息先攒着。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(10.dp))
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("启用", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                    GlassSwitch(
                        checked = rules.quietHoursEnabled,
                        onCheckedChange = { on -> update { it.copy(quietHoursEnabled = on) } }
                    )
                }
                Spacer(Modifier.height(10.dp))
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
            GlassCard {
                Text("去重", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(6.dp))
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
                Spacer(Modifier.height(12.dp))
                GlassButton(
                    text = "保存",
                    onClick = {
                        val seconds = dedupeText.toIntOrNull() ?: 0
                        update { it.copy(dedupeSeconds = seconds.coerceIn(0, 3600)) }
                    },
                    icon = Icons.Rounded.Check
                )
            }
        }
    }
}

@Composable
private fun PackageRow(pkg: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .bounceClick { onChange(!checked) }
            .padding(vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val shape = RoundedCornerShape(8.dp)
        Box(
            Modifier
                .size(24.dp)
                .clip(shape)
                .background(if (checked) SystemBlue else Color.Transparent)
                .border(
                    width = 1.5.dp,
                    color = if (checked) SystemBlue else MaterialTheme.colorScheme.outline,
                    shape = shape
                ),
            contentAlignment = Alignment.Center
        ) {
            if (checked) {
                Icon(
                    Icons.Rounded.Check,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Text(pkg, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
    }
}

private fun String.splitToKeywords(): List<String> =
    split(',', '，').map { it.trim() }.filter { it.isNotBlank() }

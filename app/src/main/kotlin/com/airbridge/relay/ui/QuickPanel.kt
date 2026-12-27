package com.airbridge.relay.ui

import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.automirrored.rounded.InsertDriveFile
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.airbridge.relay.core.AppGraph
import com.airbridge.relay.i18n.AppLanguage
import com.airbridge.relay.transfer.QuickDrop
import com.airbridge.relay.transfer.QuickLink
import com.airbridge.relay.transfer.TransferFileOpener
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@Composable
internal fun QuickPanel(scan: () -> Unit) {
    val peer by QuickDrop.peer.collectAsStateWithLifecycle()
    val online by QuickDrop.online.collectAsStateWithLifecycle()
    val enabled by QuickDrop.enabled.collectAsStateWithLifecycle()
    val message by QuickDrop.message.collectAsStateWithLifecycle()
    val files by QuickDrop.latest.collectAsStateWithLifecycle()
    val transfer by QuickDrop.progress.collectAsStateWithLifecycle()
    var confirm by remember { mutableStateOf(false) }
    var more by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val computer = peer
    Column(Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
        if (computer == null) {
            ActionLine(Icons.Rounded.Computer, "跨设备快投", "扫码绑定电脑", scan)
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Computer, null, tint = accentColor())
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("跨设备快投", style = MaterialTheme.typography.titleMedium)
                    Text(computer.name, style = MaterialTheme.typography.bodySmall, color = mutedTextColor(),
                        localize = false, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                GlassSwitch(enabled, QuickDrop::enable)
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(when {
                    message.isNotBlank() -> message
                    !enabled -> "已暂停接收"
                    online -> "已连接 · 自动接收"
                    else -> "等待同一局域网内的电脑"
                }, style = MaterialTheme.typography.bodySmall, color = if (online) accentColor() else mutedTextColor(),
                    modifier = Modifier.weight(1f))
                TextButton(onClick = { confirm = true }) { Text("解除绑定") }
            }
            transfer?.let {
                Text(it.name, localize = false, maxLines = 1, overflow = TextOverflow.Ellipsis)
                LinearProgressIndicator(progress = { it.done.toFloat() / it.total.coerceAtLeast(1) },
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp))
            }
            files.take(if (more) files.size else 2).forEach { file ->
                Row(Modifier.fillMaxWidth().rowPress {
                    TransferFileOpener.open(context, file.name, file.path, file.uri)?.let {
                        Toast.makeText(context, AppLanguage.translate(it), Toast.LENGTH_SHORT).show()
                    }
                }.heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.AutoMirrored.Rounded.InsertDriveFile, null, Modifier.size(20.dp), tint = accentColor())
                    Spacer(Modifier.width(10.dp))
                    Text(file.name, Modifier.weight(1f), localize = false, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("打开", style = MaterialTheme.typography.labelMedium, color = accentColor())
                }
            }
            if (files.size > 2) Disclosure(if (more) "收起" else "展开", more) { more = !more }
            Spacer(Modifier.height(12.dp))
        }
    }
    if (confirm) AlertDialog(
        onDismissRequest = { confirm = false }, title = { Text("解除绑定") },
        text = { Text("解除后将停止自动接收，再次连接需要重新扫码。") },
        confirmButton = { TextButton(onClick = { QuickDrop.forget(); confirm = false }) { Text("解除绑定") } },
        dismissButton = { TextButton(onClick = { confirm = false }) { Text("取消") } }
    )
}

@Composable
internal fun QuickPairDialog(link: QuickLink, dismiss: () -> Unit) {
    val context = LocalContext.current.applicationContext
    val peer by QuickDrop.peer.collectAsStateWithLifecycle()
    var busy by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = { if (!busy) dismiss() },
        title = { Text("绑定快投电脑") },
        text = {
            Column {
                Text(link.name, localize = false, style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(10.dp))
                Text(if (peer != null) "请先解除当前电脑的绑定"
                    else "仅绑定你信任的电脑。同一局域网内，这台手机会自动保存电脑拖入的文件，可随时暂停。")
            }
        },
        confirmButton = {
            if (peer == null) TextButton(enabled = !busy, onClick = {
                busy = true
                AppGraph.scope.launch(Dispatchers.Main) {
                    try {
                        QuickDrop.pair(link)
                        QuickDrop.ensureRunning()
                    } catch (_: Exception) {
                        Toast.makeText(context, AppLanguage.translate("绑定失败，请检查同一 Wi-Fi 和二维码有效期"),
                            Toast.LENGTH_LONG).show()
                    } finally {
                        busy = false
                        dismiss()
                    }
                }
            }) { Text(if (busy) "连接中…" else "绑定并自动接收") }
        },
        dismissButton = { TextButton(enabled = !busy, onClick = dismiss) { Text("取消") } }
    )
}

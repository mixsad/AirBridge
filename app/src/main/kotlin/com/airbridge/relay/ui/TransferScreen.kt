package com.airbridge.relay.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.airbridge.relay.transfer.ReceivedFile
import com.airbridge.relay.transfer.SharedFile
import com.airbridge.relay.transfer.TransferServer
import com.airbridge.relay.transfer.UploadProgress
import java.util.Locale

/**
 * 局域网传输：安卓开一个临时局域网地址，iPhone 用 Safari 打开即可双向传文件。
 */
@Composable
fun TransferScreen() {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val state by TransferServer.state.collectAsStateWithLifecycle()
    val sharedFiles by TransferServer.sharedFiles.collectAsStateWithLifecycle()
    val receivedFiles by TransferServer.receivedFiles.collectAsStateWithLifecycle()
    val uploadProgress by TransferServer.uploadProgress.collectAsStateWithLifecycle()

    val resumeTick = rememberResumeTick()
    var permissionTick by remember { mutableIntStateOf(0) }
    val needsLegacyPermission = Build.VERSION.SDK_INT < Build.VERSION_CODES.Q
    val storageGranted = remember(needsLegacyPermission, resumeTick, permissionTick) {
        !needsLegacyPermission || ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.WRITE_EXTERNAL_STORAGE
        ) == PackageManager.PERMISSION_GRANTED
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { permissionTick++ }

    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        uris.forEach { uri -> TransferServer.addSharedFile(context, uri) }
    }

    fun copyAddress(address: String) {
        clipboard.setText(AnnotatedString(address))
        Toast.makeText(context.applicationContext, "地址已复制", Toast.LENGTH_SHORT).show()
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 22.dp, end = 22.dp, top = 10.dp, bottom = 32.dp)
    ) {
        item { PageHeader("传输") }

        item {
            Spacer(Modifier.height(20.dp))
            TransferHero(
                state = state,
                onStart = { TransferServer.start(context) },
                onStop = { TransferServer.stop() },
                onCopyAddress = ::copyAddress
            )
        }

        if (needsLegacyPermission && !storageGranted && state is TransferServer.State.Running) {
            item {
                Spacer(Modifier.height(14.dp))
                GlassCard(padding = PaddingValues(horizontal = 16.dp, vertical = 14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("允许写入下载目录", style = MaterialTheme.typography.titleSmall)
                            Spacer(Modifier.height(2.dp))
                            Text(
                                "Android 9 及以下需要这个权限，才能把收到的文件存到公共的「下载」目录。",
                                style = MaterialTheme.typography.bodySmall,
                                color = mutedTextColor()
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        SmallButton(
                            text = "授予",
                            onClick = {
                                permissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                            }
                        )
                    }
                }
            }
        }

        item {
            Spacer(Modifier.height(26.dp))
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SectionCaption("共享给 iPhone")
                Spacer(Modifier.weight(1f))
                Text(
                    "选择文件",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .bounceClick { picker.launch(arrayOf("*/*")) }
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                )
            }
            Spacer(Modifier.height(10.dp))
            if (sharedFiles.isEmpty()) {
                GlassCard(padding = PaddingValues(horizontal = 16.dp, vertical = 16.dp)) {
                    Text(
                        "还没有共享文件。点右上角「选择文件」，选中的文件会出现在 iPhone 浏览器里，点一下就能下载。",
                        style = MaterialTheme.typography.bodySmall,
                        color = mutedTextColor()
                    )
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    sharedFiles.forEach { file ->
                        SharedFileTile(file) { TransferServer.removeSharedFile(file.id) }
                    }
                }
            }
        }

        item {
            Spacer(Modifier.height(26.dp))
            SectionCaption("收到的文件")
            Spacer(Modifier.height(10.dp))
            uploadProgress?.let { progress ->
                UploadProgressCard(progress)
                Spacer(Modifier.height(10.dp))
            }
            if (receivedFiles.isEmpty() && uploadProgress == null) {
                GlassCard(padding = PaddingValues(horizontal = 16.dp, vertical = 16.dp)) {
                    Text(
                        "iPhone 传过来的文件会出现在这里，并自动保存到「下载 / AirBridge」。",
                        style = MaterialTheme.typography.bodySmall,
                        color = mutedTextColor()
                    )
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    receivedFiles.forEach { file -> ReceivedFileTile(file) }
                }
            }
        }
    }
}

@Composable
private fun TransferHero(
    state: TransferServer.State,
    onStart: () -> Unit,
    onStop: () -> Unit,
    onCopyAddress: (String) -> Unit
) {
    val running = state as? TransferServer.State.Running
    val active = running != null
    val statusText = when (state) {
        is TransferServer.State.Stopped -> "未开启"
        is TransferServer.State.Starting -> "正在开启…"
        is TransferServer.State.Running -> "已开启 · 同一 Wi-Fi 下可访问"
        is TransferServer.State.Failed -> "开启失败"
    }
    val statusColor = when (state) {
        is TransferServer.State.Running -> SystemGreen
        is TransferServer.State.Failed -> SystemOrange
        else -> mutedTextColor()
    }

    GlassCard(padding = PaddingValues(18.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(13.dp))
                    .background(accentColor().copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Rounded.Wifi,
                    contentDescription = null,
                    tint = if (active) accentColor() else mutedTextColor(),
                    modifier = Modifier.size(21.dp)
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("局域网传文件", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(2.dp))
                Text(
                    statusText,
                    style = MaterialTheme.typography.bodySmall,
                    color = statusColor
                )
            }
        }

        Spacer(Modifier.height(14.dp))

        when (state) {
            is TransferServer.State.Stopped -> {
                Text(
                    "两台设备连同一个 Wi-Fi，用 iPhone 的 Safari 打开一个局域网地址，就能双向传照片、视频和文件；文件不经过任何服务器。",
                    style = MaterialTheme.typography.bodySmall,
                    color = mutedTextColor()
                )
                Spacer(Modifier.height(14.dp))
                GlassButton(
                    text = "开启局域网传输",
                    onClick = onStart,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            is TransferServer.State.Starting -> {
                Text(
                    "正在准备局域网地址…",
                    style = MaterialTheme.typography.bodySmall,
                    color = mutedTextColor()
                )
            }

            is TransferServer.State.Failed -> {
                Text(
                    state.message,
                    style = MaterialTheme.typography.bodySmall,
                    color = SystemOrange
                )
                Spacer(Modifier.height(14.dp))
                GlassButton(
                    text = "重新开启",
                    onClick = onStart,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            is TransferServer.State.Running -> {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(fillColor())
                        .padding(16.dp)
                ) {
                    Text(
                        "在 iPhone 的 Safari 里打开",
                        style = MaterialTheme.typography.labelSmall,
                        color = mutedTextColor()
                    )
                    Spacer(Modifier.height(5.dp))
                    Text(
                        state.address,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.SemiBold
                        )
                    )
                    Spacer(Modifier.height(14.dp))
                    Text(
                        "配对码",
                        style = MaterialTheme.typography.labelSmall,
                        color = mutedTextColor()
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        state.pairCode.chunked(3).joinToString(" "),
                        style = MaterialTheme.typography.headlineMedium.copy(
                            fontFamily = FontFamily.Monospace,
                            letterSpacing = 2.sp
                        )
                    )
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    "同一 Wi-Fi 下用 Safari 打开上面的地址，输入配对码即可连接；传输时请保持浏览器页面在前台。",
                    style = MaterialTheme.typography.bodySmall,
                    color = mutedTextColor()
                )
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    GlassButton(
                        text = "复制地址",
                        onClick = { onCopyAddress(state.address) },
                        modifier = Modifier.weight(1f),
                        icon = Icons.Rounded.ContentCopy
                    )
                    GlassButton(
                        text = "关闭传输",
                        onClick = onStop,
                        modifier = Modifier.weight(1f),
                        primary = false
                    )
                }
            }
        }
    }
}

@Composable
private fun SharedFileTile(file: SharedFile, onRemove: () -> Unit) {
    GlassTile {
        Icon(
            Icons.Rounded.Description,
            contentDescription = null,
            tint = accentColor(),
            modifier = Modifier.size(20.dp)
        )
        Spacer(Modifier.width(13.dp))
        Column(Modifier.weight(1f)) {
            Text(
                file.name,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            Text(
                formatFileSize(file.size),
                style = MaterialTheme.typography.bodySmall,
                color = mutedTextColor()
            )
        }
        Spacer(Modifier.width(8.dp))
        Box(
            Modifier
                .size(32.dp)
                .clip(CircleShape)
                .bounceClick(onClick = onRemove),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.Rounded.Close,
                contentDescription = "移除",
                tint = mutedTextColor(),
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun ReceivedFileTile(file: ReceivedFile) {
    GlassTile {
        Icon(
            Icons.Rounded.CheckCircle,
            contentDescription = null,
            tint = SystemGreen,
            modifier = Modifier.size(20.dp)
        )
        Spacer(Modifier.width(13.dp))
        Column(Modifier.weight(1f)) {
            Text(
                file.name,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            Text(
                "已保存 · ${formatFileSize(file.size)}",
                style = MaterialTheme.typography.bodySmall,
                color = mutedTextColor()
            )
            Spacer(Modifier.height(1.dp))
            Text(
                file.path,
                style = MaterialTheme.typography.labelSmall,
                color = mutedTextColor(),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun UploadProgressCard(progress: UploadProgress) {
    val fraction = if (progress.total > 0) {
        (progress.uploaded.toFloat() / progress.total).coerceIn(0f, 1f)
    } else {
        0f
    }
    GlassCard(padding = PaddingValues(horizontal = 16.dp, vertical = 14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    "正在接收 ${progress.name}",
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    "${formatFileSize(progress.uploaded)} / ${formatFileSize(progress.total)} · ${(fraction * 100).toInt()}%",
                    style = MaterialTheme.typography.bodySmall,
                    color = mutedTextColor()
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .height(5.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(fillColor())
        ) {
            Box(
                Modifier
                    .fillMaxWidth(fraction)
                    .height(5.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(accentColor())
            )
        }
    }
}

private fun formatFileSize(bytes: Long): String = when {
    bytes < 0 -> "未知大小"
    bytes < 1024 -> "$bytes B"
    bytes < 1024 * 1024 -> String.format(Locale.getDefault(), "%.1f KB", bytes / 1024.0)
    bytes < 1024L * 1024 * 1024 -> String.format(Locale.getDefault(), "%.1f MB", bytes / 1024.0 / 1024.0)
    else -> String.format(Locale.getDefault(), "%.2f GB", bytes / 1024.0 / 1024.0 / 1024.0)
}

package com.airbridge.relay.classic

import android.Manifest
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.airbridge.relay.transfer.OutboxFile
import com.airbridge.relay.transfer.OutboxStatus
import com.airbridge.relay.transfer.QrCode
import com.airbridge.relay.transfer.ReceivedFile
import com.airbridge.relay.transfer.RemoteSharedFile
import com.airbridge.relay.transfer.SavedDownload
import com.airbridge.relay.transfer.SharedFile
import com.airbridge.relay.transfer.TransferClient
import com.airbridge.relay.transfer.TransferFileOpener
import com.airbridge.relay.transfer.TransferLink
import com.airbridge.relay.transfer.QuickLink
import com.airbridge.relay.ui.QuickPanel
import com.airbridge.relay.ui.QuickPairDialog
import com.airbridge.relay.ui.QuickTextPanel
import com.airbridge.relay.transfer.TransferProgress
import com.airbridge.relay.transfer.TransferServer
import com.airbridge.relay.transfer.UploadProgress
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import java.util.Locale

/**
 * 局域网传输：开启后出示二维码，另一台手机扫码即可双向传文件。
 *
 * 对方用 iPhone 相机扫码直接打开浏览器页面；安卓用 AirBridge 的「扫码连接」或
 * 深链直接进入本页的接收模式，配对成功后上传、下载都在 App 内完成。
 */
@Composable
fun TransferScreen(
    transferLink: TransferLink? = null,
    onTransferLinkConsumed: () -> Unit = {}
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val state by TransferServer.state.collectAsStateWithLifecycle()
    val sharedFiles by TransferServer.sharedFiles.collectAsStateWithLifecycle()
    val receivedFiles by TransferServer.receivedFiles.collectAsStateWithLifecycle()
    val uploadProgress by TransferServer.uploadProgress.collectAsStateWithLifecycle()

    val clientState by TransferClient.state.collectAsStateWithLifecycle()
    val outbox by TransferClient.outbox.collectAsStateWithLifecycle()
    val clientUploadProgress by TransferClient.uploadProgress.collectAsStateWithLifecycle()
    val clientDownloadProgress by TransferClient.downloadProgress.collectAsStateWithLifecycle()
    val downloads by TransferClient.downloads.collectAsStateWithLifecycle()
    val actionError by TransferClient.actionError.collectAsStateWithLifecycle()

    var quickLink by remember { mutableStateOf<QuickLink?>(null) }
    var showScanner by remember { mutableStateOf(false) }
    val latestContext by rememberUpdatedState(context)

    val resumeTick = rememberResumeTick()
    var permissionTick by remember { mutableIntStateOf(0) }
    val needsLegacyPermission = android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.Q
    val storageGranted = remember(needsLegacyPermission, resumeTick, permissionTick) {
        !needsLegacyPermission || ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.WRITE_EXTERNAL_STORAGE
        ) == PackageManager.PERMISSION_GRANTED
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { permissionTick++ }

    val hostPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        uris.forEach { uri -> TransferServer.addSharedFile(context, uri) }
    }

    val receiverPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            TransferClient.addOutboxFiles(context, uris)
            TransferClient.sendPending(context)
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            showScanner = true
        } else {
            Toast.makeText(
                context.applicationContext,
                com.airbridge.relay.i18n.AppLanguage.translate("需要相机权限才能扫码连接"),
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    fun openScanner() {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED
        if (granted) {
            showScanner = true
        } else {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    fun copyAddress(address: String) {
        clipboard.setText(AnnotatedString(address))
        Toast.makeText(
            context.applicationContext,
            com.airbridge.relay.i18n.AppLanguage.translate("地址已复制"),
            Toast.LENGTH_SHORT
        ).show()
    }

    /** 点开收到的文件：APK 交给系统安装器，照片和文档交给系统默认应用。 */
    fun openFile(name: String, path: String, uri: String?) {
        val error = TransferFileOpener.open(context, name, path, uri)
        if (error != null) {
            Toast.makeText(
                context.applicationContext,
                com.airbridge.relay.i18n.AppLanguage.translate(error),
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    // 从系统相机 / 浏览器深链进入：自动连上对方并停留在传输页
    LaunchedEffect(transferLink) {
        if (transferLink != null) {
            TransferClient.connect(transferLink.host, transferLink.port, transferLink.code)
            onTransferLinkConsumed()
        }
    }

    // 连接期间定时刷新对方共享的文件
    val connected = clientState is TransferClient.State.Connected
    LaunchedEffect(connected) {
        if (connected) {
            while (isActive) {
                delay(3000)
                TransferClient.refresh()
            }
        }
    }

    Column(Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize().imePadding(),
            contentPadding = PaddingValues(start = 22.dp, end = 22.dp, top = 10.dp, bottom = 32.dp)
        ) {
            item { PageHeader("传输") }

            item("quick") { QuickPanel(::openScanner) }
            item("text") { QuickTextPanel() }
            item {
                Spacer(Modifier.height(20.dp))
                when (val client = clientState) {
                    is TransferClient.State.Idle -> HostHero(
                        state = state,
                        onStart = { TransferServer.start(context) },
                        onStop = { TransferServer.stop() },
                        onCopyAddress = ::copyAddress,
                        onScan = ::openScanner
                    )

                    is TransferClient.State.Connecting -> ConnectingCard(
                        client = client,
                        onCancel = { TransferClient.disconnect() }
                    )

                    is TransferClient.State.Failed -> ConnectFailedCard(
                        message = client.message,
                        onRetry = ::openScanner,
                        onClose = { TransferClient.disconnect() }
                    )

                    is TransferClient.State.Connected -> ConnectedCard(
                        client = client,
                        onDisconnect = { TransferClient.disconnect() }
                    )
                }
            }

            if (clientState is TransferClient.State.Idle) {
                item {
                    hostSharedSection(
                        state = state,
                        sharedFiles = sharedFiles,
                        needsLegacyPermission = needsLegacyPermission,
                        storageGranted = storageGranted,
                        onGrantLegacyPermission = {
                            permissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                        },
                        onPick = { hostPicker.launch(arrayOf("*/*")) }
                    )
                }
                item {
                    hostReceivedSection(
                        receivedFiles = receivedFiles,
                        uploadProgress = uploadProgress,
                        onOpen = { file -> openFile(file.name, file.path, file.uri) }
                    )
                }
            } else if (clientState is TransferClient.State.Connected) {
                val client = clientState as TransferClient.State.Connected
                item {
                    Spacer(Modifier.height(26.dp))
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        SectionCaption("发送给 ${client.device}")
                        Spacer(Modifier.weight(1f))
                        Text(
                            "选择文件",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .bounceClick { receiverPicker.launch(arrayOf("*/*")) }
                                .padding(horizontal = 8.dp, vertical = 6.dp)
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    clientUploadProgress?.let { progress ->
                        TransferProgressCard("正在发送", progress.name, progress.done, progress.total)
                        Spacer(Modifier.height(10.dp))
                    }
                    if (outbox.isEmpty()) {
                        GlassCard(padding = PaddingValues(horizontal = 16.dp, vertical = 16.dp)) {
                            Text(
                                "点右上角「选择文件」，选中的文件会自动发送到对方手机，保存到对方的「下载 / AirBridge」。",
                                style = MaterialTheme.typography.bodySmall,
                                color = mutedTextColor()
                            )
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            outbox.forEach { file ->
                                OutboxFileTile(
                                    file = file,
                                    sending = file.status is OutboxStatus.Waiting && clientUploadProgress?.name == file.name,
                                    onRetry = { TransferClient.retryOutboxFile(latestContext, file.id) },
                                    onRemove = { TransferClient.removeOutboxFile(file.id) }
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
                        SectionCaption("${client.device} 共享的文件")
                        Spacer(Modifier.weight(1f))
                        Text(
                            "刷新",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .bounceClick { TransferClient.refresh() }
                                .padding(horizontal = 8.dp, vertical = 6.dp)
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    clientDownloadProgress?.let { progress ->
                        TransferProgressCard("正在下载", progress.name, progress.done, progress.total)
                        Spacer(Modifier.height(10.dp))
                    }
                    actionError?.let { message ->
                        GlassCard(padding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)) {
                            Text(
                                message,
                                style = MaterialTheme.typography.bodySmall,
                                color = SystemOrange
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                    }
                    if (client.files.isEmpty()) {
                        GlassCard(padding = PaddingValues(horizontal = 16.dp, vertical = 16.dp)) {
                            Text(
                                "对方还没有共享文件。让对方在 AirBridge「传输」页选择文件后，点右上角「刷新」。",
                                style = MaterialTheme.typography.bodySmall,
                                color = mutedTextColor()
                            )
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            client.files.forEach { file ->
                                RemoteFileTile(
                                    file = file,
                                    enabled = clientDownloadProgress == null,
                                    onDownload = { TransferClient.download(latestContext, file) }
                                )
                            }
                        }
                    }
                    if (downloads.isNotEmpty()) {
                        Spacer(Modifier.height(22.dp))
                        SectionCaption("已收到的文件")
                        Spacer(Modifier.height(10.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            downloads.forEach { saved ->
                                SavedCard(saved) { openFile(saved.name, saved.path, saved.uri) }
                            }
                        }
                    }
                }
            }
        }
    }

    quickLink?.let { QuickPairDialog(it) { quickLink = null } }
    if (showScanner) {
        QrScannerDialog(
            title = "扫码连接设备",
            hint = "请对准电脑快投或临时互传的二维码",
            onDismiss = { showScanner = false },
            onScanned = { raw ->
                val quick = QuickLink.parse(raw)
                val link = TransferLink.parse(raw)
                showScanner = false
                if (quick != null) {
                    quickLink = quick
                } else if (link == null) {
                    Toast.makeText(
                        latestContext.applicationContext,
                        com.airbridge.relay.i18n.AppLanguage.translate("没有识别到 AirBridge 的传输二维码，请重试"),
                        Toast.LENGTH_SHORT
                    ).show()
                } else {
                    TransferClient.connect(link.host, link.port, link.code)
                }
            }
        )
    }
}

@Composable
private fun hostSharedSection(
    state: TransferServer.State,
    sharedFiles: List<SharedFile>,
    needsLegacyPermission: Boolean,
    storageGranted: Boolean,
    onGrantLegacyPermission: () -> Unit,
    onPick: () -> Unit
) {
    if (needsLegacyPermission && !storageGranted && state is TransferServer.State.Running) {
        Column {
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
                    SmallButton(text = "授予", onClick = onGrantLegacyPermission)
                }
            }
        }
    }
    Column {
        Spacer(Modifier.height(26.dp))
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SectionCaption("共享给另一台设备")
            Spacer(Modifier.weight(1f))
            Text(
                "选择文件",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .bounceClick(onClick = onPick)
                    .padding(horizontal = 8.dp, vertical = 6.dp)
            )
        }
        Spacer(Modifier.height(10.dp))
        if (sharedFiles.isEmpty()) {
            GlassCard(padding = PaddingValues(horizontal = 16.dp, vertical = 16.dp)) {
                Text(
                    "还没有共享文件。点右上角「选择文件」，选中的文件会出现在另一台设备的浏览器里，点一下就能下载。",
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
}

@Composable
private fun hostReceivedSection(
    receivedFiles: List<ReceivedFile>,
    uploadProgress: UploadProgress?,
    onOpen: (ReceivedFile) -> Unit
) {
    Column {
        Spacer(Modifier.height(26.dp))
        SectionCaption("收到的文件")
        Spacer(Modifier.height(10.dp))
        uploadProgress?.let { progress ->
            TransferProgressCard("正在接收", progress.name, progress.uploaded, progress.total)
            Spacer(Modifier.height(10.dp))
        }
        if (receivedFiles.isEmpty() && uploadProgress == null) {
            GlassCard(padding = PaddingValues(horizontal = 16.dp, vertical = 16.dp)) {
                Text(
                    "另一台设备传过来的文件会出现在这里，并自动保存到「下载 / AirBridge」，点一下就能打开或安装。",
                    style = MaterialTheme.typography.bodySmall,
                    color = mutedTextColor()
                )
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                receivedFiles.forEach { file -> ReceivedFileTile(file) { onOpen(file) } }
            }
        }
    }
}

@Composable
private fun HostHero(
    state: TransferServer.State,
    onStart: () -> Unit,
    onStop: () -> Unit,
    onCopyAddress: (String) -> Unit,
    onScan: () -> Unit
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
                    "两台手机连同一个 Wi-Fi，一台开启后出示二维码，另一台扫码就能双向传照片、视频和文件；文件不经过任何服务器。",
                    style = MaterialTheme.typography.bodySmall,
                    color = mutedTextColor()
                )
                Spacer(Modifier.height(14.dp))
                GlassButton(
                    text = "开启局域网传输",
                    onClick = onStart,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(10.dp))
                GlassButton(
                    text = "扫码连接设备",
                    onClick = onScan,
                    modifier = Modifier.fillMaxWidth(),
                    primary = false,
                    icon = Icons.Rounded.QrCodeScanner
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
                Spacer(Modifier.height(10.dp))
                GlassButton(
                    text = "扫码连接设备",
                    onClick = onScan,
                    modifier = Modifier.fillMaxWidth(),
                    primary = false,
                    icon = Icons.Rounded.QrCodeScanner
                )
            }

            is TransferServer.State.Running -> {
                val payload = remember(state.host, state.port, state.pairCode) {
                    TransferLink(state.host, state.port, state.pairCode).qrContent()
                }
                Column(
                    Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        "用另一台手机扫码连接",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "安卓手机用 AirBridge「扫码连接」；iPhone 用相机扫码，会直接打开浏览器页面。",
                        style = MaterialTheme.typography.bodySmall,
                        color = mutedTextColor(),
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(14.dp))
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(18.dp))
                            .background(Color.White)
                            .padding(12.dp)
                    ) {
                        QrCodeImage(payload, Modifier.size(208.dp))
                    }
                    Spacer(Modifier.height(14.dp))
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(fillColor())
                            .padding(horizontal = 14.dp, vertical = 12.dp)
                    ) {
                        Text(
                            "也可以手动连接",
                            style = MaterialTheme.typography.labelSmall,
                            color = mutedTextColor()
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            state.address,
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.SemiBold
                            )
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            "配对码  ${state.pairCode.chunked(3).joinToString(" ")}",
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                            color = mutedTextColor()
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    Text(
                        "传输时请保持另一台手机的浏览器页面在前台。",
                        style = MaterialTheme.typography.bodySmall,
                        color = mutedTextColor(),
                        textAlign = TextAlign.Center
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
}

@Composable
private fun QrCodeImage(content: String, modifier: Modifier = Modifier) {
    val bitmap = remember(content) { QrCode.generate(content) }
    if (bitmap != null) {
        Image(
            bitmap = bitmap.asImageBitmap(),
            contentDescription = "局域网传输二维码",
            modifier = modifier,
            contentScale = ContentScale.Fit,
            filterQuality = FilterQuality.None
        )
    }
}

@Composable
private fun ConnectingCard(client: TransferClient.State.Connecting, onCancel: () -> Unit) {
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
                    tint = accentColor(),
                    modifier = Modifier.size(21.dp)
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("正在连接另一台手机…", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(2.dp))
                Text(
                    "${client.host}:${client.port}",
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    color = mutedTextColor()
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        Text(
            "请确认两台手机连在同一个 Wi-Fi，且对方还开着传输页面。",
            style = MaterialTheme.typography.bodySmall,
            color = mutedTextColor()
        )
        Spacer(Modifier.height(14.dp))
        GlassButton(
            text = "取消",
            onClick = onCancel,
            modifier = Modifier.fillMaxWidth(),
            primary = false
        )
    }
}

@Composable
private fun ConnectFailedCard(message: String, onRetry: () -> Unit, onClose: () -> Unit) {
    GlassCard(padding = PaddingValues(18.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(13.dp))
                    .background(SystemOrange.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Rounded.ErrorOutline,
                    contentDescription = null,
                    tint = SystemOrange,
                    modifier = Modifier.size(21.dp)
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("连接失败", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(2.dp))
                Text(
                    message,
                    style = MaterialTheme.typography.bodySmall,
                    color = mutedTextColor()
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            GlassButton(
                text = "重新扫码",
                onClick = onRetry,
                modifier = Modifier.weight(1f)
            )
            GlassButton(
                text = "关闭",
                onClick = onClose,
                modifier = Modifier.weight(1f),
                primary = false
            )
        }
    }
}

@Composable
private fun ConnectedCard(client: TransferClient.State.Connected, onDisconnect: () -> Unit) {
    GlassCard(padding = PaddingValues(18.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(13.dp))
                    .background(SystemGreen.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Rounded.CheckCircle,
                    contentDescription = null,
                    tint = SystemGreen,
                    modifier = Modifier.size(21.dp)
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("已连接 ${client.device}", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(2.dp))
                Text(
                    "两台手机在同一 Wi-Fi 内直传，文件不经过任何服务器。",
                    style = MaterialTheme.typography.bodySmall,
                    color = mutedTextColor()
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        GlassButton(
            text = "断开连接",
            onClick = onDisconnect,
            modifier = Modifier.fillMaxWidth(),
            primary = false
        )
    }
}

@Composable
private fun SavedCard(saved: SavedDownload, onOpen: () -> Unit) {
    GlassTile(onClick = onOpen) {
        Icon(
            receivedFileIcon(saved.name),
            contentDescription = null,
            tint = accentColor(),
            modifier = Modifier.size(20.dp)
        )
        Spacer(Modifier.width(13.dp))
        Column(Modifier.weight(1f)) {
            Text(
                saved.name,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                localize = false
            )
            Spacer(Modifier.height(2.dp))
            Text(
                "已收到 · ${if (saved.size >= 0) "${formatFileSize(saved.size)} · " else ""}${openActionLabel(saved.name)}",
                style = MaterialTheme.typography.bodySmall,
                color = SystemGreen
            )
            Spacer(Modifier.height(1.dp))
            Text(
                saved.path,
                style = MaterialTheme.typography.labelSmall,
                color = mutedTextColor(),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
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
private fun OutboxFileTile(
    file: OutboxFile,
    sending: Boolean,
    onRetry: () -> Unit,
    onRemove: () -> Unit
) {
    GlassTile {
        val icon = when (file.status) {
            is OutboxStatus.Sent -> Icons.Rounded.CheckCircle
            is OutboxStatus.Failed -> Icons.Rounded.ErrorOutline
            else -> Icons.Rounded.Description
        }
        val iconTint = when (file.status) {
            is OutboxStatus.Sent -> SystemGreen
            is OutboxStatus.Failed -> SystemOrange
            else -> accentColor()
        }
        Icon(
            icon,
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier.size(20.dp)
        )
        Spacer(Modifier.width(13.dp))
        Column(Modifier.weight(1f)) {
            Text(
                file.name,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                localize = false
            )
            Spacer(Modifier.height(2.dp))
            val statusText = when (val status = file.status) {
                is OutboxStatus.Waiting -> if (sending) "正在发送…" else "等待发送 · ${formatFileSize(file.size)}"
                is OutboxStatus.Sent -> "已发送 · ${formatFileSize(file.size)}"
                is OutboxStatus.Failed -> status.message
            }
            val statusColor = when (file.status) {
                is OutboxStatus.Sent -> SystemGreen
                is OutboxStatus.Failed -> SystemOrange
                else -> mutedTextColor()
            }
            Text(
                statusText,
                style = MaterialTheme.typography.bodySmall,
                color = statusColor,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.width(8.dp))
        if (file.status is OutboxStatus.Failed) {
            SmallButton(text = "重试", onClick = onRetry)
            Spacer(Modifier.width(4.dp))
        }
        if (!sending) {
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
}

@Composable
private fun RemoteFileTile(file: RemoteSharedFile, enabled: Boolean, onDownload: () -> Unit) {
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
                overflow = TextOverflow.Ellipsis,
                localize = false
            )
            Spacer(Modifier.height(2.dp))
            Text(
                formatFileSize(file.size),
                style = MaterialTheme.typography.bodySmall,
                color = mutedTextColor()
            )
        }
        Spacer(Modifier.width(8.dp))
        SmallButton(text = "下载", onClick = onDownload, enabled = enabled)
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
                overflow = TextOverflow.Ellipsis,
                localize = false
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
private fun ReceivedFileTile(file: ReceivedFile, onOpen: () -> Unit) {
    GlassTile(onClick = onOpen) {
        Icon(
            receivedFileIcon(file.name),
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
                overflow = TextOverflow.Ellipsis,
                localize = false
            )
            Spacer(Modifier.height(2.dp))
            Text(
                "已保存 · ${formatFileSize(file.size)} · ${openActionLabel(file.name)}",
                style = MaterialTheme.typography.bodySmall,
                color = mutedTextColor()
            )
            Spacer(Modifier.height(1.dp))
            Text(
                file.path,
                style = MaterialTheme.typography.labelSmall,
                color = mutedTextColor(),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                localize = false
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
private fun TransferProgressCard(label: String, name: String, uploaded: Long, total: Long) {
    val fraction = if (total > 0) {
        (uploaded.toFloat() / total).coerceIn(0f, 1f)
    } else {
        0f
    }
    GlassCard(padding = PaddingValues(horizontal = 16.dp, vertical = 14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    "$label $name",
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    "${formatFileSize(uploaded)} / ${formatFileSize(total)} · ${(fraction * 100).toInt()}%",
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

private fun isApkName(name: String): Boolean = name.endsWith(".apk", ignoreCase = true)

private fun receivedFileIcon(name: String): ImageVector {
    val ext = name.substringAfterLast('.', "").lowercase()
    return when {
        ext == "apk" -> Icons.Rounded.SystemUpdate
        ext in setOf("jpg", "jpeg", "png", "gif", "webp", "bmp", "heic", "heif") -> Icons.Rounded.Image
        else -> Icons.Rounded.Description
    }
}

private fun openActionLabel(name: String): String =
    com.airbridge.relay.i18n.AppLanguage.translate(if (isApkName(name)) "点按安装" else "点按打开")

private fun formatFileSize(bytes: Long): String = when {
    bytes < 0 -> "未知大小"
    bytes < 1024 -> "$bytes B"
    bytes < 1024 * 1024 -> String.format(Locale.getDefault(), "%.1f KB", bytes / 1024.0)
    bytes < 1024L * 1024 * 1024 -> String.format(Locale.getDefault(), "%.1f MB", bytes / 1024.0 / 1024.0)
    else -> String.format(Locale.getDefault(), "%.2f GB", bytes / 1024.0 / 1024.0 / 1024.0)
}

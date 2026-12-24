package com.airbridge.relay.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.airbridge.relay.send.DesktopPairing

/** 电脑端通道的扫码配对卡片：配对成功后展示电脑名称，并允许重新扫码。 */
@Composable
fun DesktopPairingCard(
    params: Map<String, String>,
    onPaired: (Map<String, String>) -> Unit
) {
    val context = LocalContext.current
    val paired = params["topic"].orEmpty().isNotBlank() && params["key"].orEmpty().isNotBlank()
    val desktopName = params["name"].orEmpty().ifBlank { "AirBridge Desktop" }
    var showScanner by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) showScanner = true else error = "需要相机权限才能扫码"
    }

    fun openScanner() {
        error = null
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED
        if (granted) showScanner = true else cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
    }

    GlassCard(padding = PaddingValues(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(accentColor().copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Rounded.Computer,
                    contentDescription = null,
                    tint = accentColor(),
                    modifier = Modifier.size(21.dp)
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    if (paired) "已配对电脑" else "还没有配对电脑",
                    style = MaterialTheme.typography.titleSmall
                )
                Text(
                    if (paired) desktopName else "在电脑上打开 AirBridge 桌面端，扫描屏幕上的二维码。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        GlassButton(
            text = if (paired) "重新扫码配对" else "扫码配对",
            onClick = ::openScanner,
            primary = !paired,
            icon = Icons.Rounded.QrCodeScanner,
            modifier = Modifier.fillMaxWidth()
        )
        error?.let { message ->
            Spacer(Modifier.height(10.dp))
            Text(
                message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error
            )
        }
    }

    if (showScanner) {
        QrScannerDialog(
            onDismiss = { showScanner = false },
            onScanned = { raw ->
                val pairing = DesktopPairing.parse(raw)
                if (pairing == null) {
                    error = "二维码无效，请确认扫描的是 AirBridge 桌面端的配对码"
                    showScanner = false
                } else {
                    error = null
                    onPaired(pairing.toParams())
                    showScanner = false
                }
            },
            title = "对准电脑屏幕上的二维码",
            hint = "打开电脑上的 AirBridge 桌面端，扫描屏幕上的配对码"
        )
    }
}

package com.airbridge.relay.ui

import android.os.Handler
import android.os.Looper
import android.util.Size
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/** 全屏扫码：识别二维码后把原始内容回调出去，由调用方解析传输链接。 */
@Composable
fun QrScannerDialog(
    onDismiss: () -> Unit,
    onScanned: (String) -> Unit,
    title: String = "对准另一台手机上的二维码",
    hint: String = "iPhone 用相机扫码直接打开浏览器；安卓用 AirBridge 扫码进入传输页"
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        var cameraError by remember { mutableStateOf<String?>(null) }
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black)
        ) {
            CameraQrPreview(
                onScanned = onScanned,
                onError = { cameraError = "没有检测到可用的相机，无法扫码" }
            )

            Box(
                Modifier
                    .align(Alignment.Center)
                    .size(250.dp)
                    .border(2.dp, Color.White.copy(alpha = 0.9f), RoundedCornerShape(24.dp))
            )

            Column(
                Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(start = 28.dp, end = 28.dp, top = 32.dp, bottom = 96.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    cameraError ?: title,
                    style = MaterialTheme.typography.titleMedium,
                    color = if (cameraError != null) Color(0xFFFFB340) else Color.White,
                    textAlign = TextAlign.Center
                )
                Text(
                    hint,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.72f),
                    textAlign = TextAlign.Center
                )
            }

            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .padding(16.dp)
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.45f))
                    .bounceClick(onClick = onDismiss),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Rounded.Close,
                    contentDescription = "关闭扫码",
                    tint = Color.White,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}

@Suppress("DEPRECATION")
@Composable
private fun CameraQrPreview(onScanned: (String) -> Unit, onError: () -> Unit) {
    val context = LocalContext.current
    val fallbackOwner = LocalLifecycleOwner.current
    val lifecycleOwner: LifecycleOwner = context as? LifecycleOwner ?: fallbackOwner
    val executor = remember { Executors.newSingleThreadExecutor() }
    val fired = remember { AtomicBoolean(false) }
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    val latestOnScanned by rememberUpdatedState(onScanned)
    val latestOnError by rememberUpdatedState(onError)
    var provider by remember { mutableStateOf<ProcessCameraProvider?>(null) }

    AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { ctx ->
            val previewView = PreviewView(ctx).apply {
                implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                scaleType = PreviewView.ScaleType.FILL_CENTER
            }
            val future = ProcessCameraProvider.getInstance(ctx)
            future.addListener({
                try {
                    val cameraProvider = future.get()
                    provider = cameraProvider
                    val selector = CameraSelector.Builder()
                        .requireLensFacing(CameraSelector.LENS_FACING_BACK)
                        .build()
                    if (!cameraProvider.hasCamera(selector)) {
                        mainHandler.post { latestOnError() }
                        return@addListener
                    }
                    val preview = Preview.Builder().build().also {
                        it.setSurfaceProvider(previewView.surfaceProvider)
                    }
                    val analysis = ImageAnalysis.Builder()
                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                        .setTargetResolution(Size(1280, 720))
                        .build()
                    analysis.setAnalyzer(executor) { image ->
                        if (!fired.get()) {
                            val text = runCatching { decodeQr(image) }.getOrNull()
                            if (!text.isNullOrBlank() && fired.compareAndSet(false, true)) {
                                mainHandler.post { latestOnScanned(text) }
                            }
                        }
                        image.close()
                    }
                    cameraProvider.unbindAll()
                    cameraProvider.bindToLifecycle(lifecycleOwner, selector, preview, analysis)
                } catch (_: Exception) {
                    mainHandler.post { latestOnError() }
                }
            }, ContextCompat.getMainExecutor(ctx))
            previewView
        }
    )

    DisposableEffect(Unit) {
        onDispose {
            runCatching { provider?.unbindAll() }
            executor.shutdown()
        }
    }
}

/** 把一帧 YUV 的亮度平面交给 ZXing 识别二维码；二维码检测本身支持任意旋转角度。 */
private fun decodeQr(image: ImageProxy): String? {
    val plane = image.planes.firstOrNull() ?: return null
    val width = image.width
    val height = image.height
    if (width <= 0 || height <= 0) return null
    val buffer = plane.buffer.duplicate()
    buffer.rewind()
    val rowStride = plane.rowStride
    val data = ByteArray(width * height)
    if (rowStride == width) {
        if (buffer.remaining() < data.size) return null
        buffer.get(data, 0, data.size)
    } else {
        for (row in 0 until height) {
            val start = row * rowStride
            if (start + width > buffer.limit()) return null
            buffer.position(start)
            buffer.get(data, row * width, width)
        }
    }
    val source = PlanarYUVLuminanceSource(data, width, height, 0, 0, width, height, false)
    val binary = BinaryBitmap(HybridBinarizer(source))
    val hints = mapOf(
        DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE),
        DecodeHintType.TRY_HARDER to true,
        DecodeHintType.CHARACTER_SET to "UTF-8"
    )
    val reader = QRCodeReader()
    return try {
        reader.decode(binary, hints).text
    } catch (_: Exception) {
        null
    } finally {
        reader.reset()
    }
}

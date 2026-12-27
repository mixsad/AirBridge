package com.airbridge.relay.transfer

import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.os.Process
import android.provider.OpenableColumns
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import com.airbridge.relay.MainActivity
import com.airbridge.relay.ui.AirBridgeTheme
import com.airbridge.relay.ui.GlassButton
import com.airbridge.relay.ui.Text
import com.airbridge.relay.ui.Wordmark
import com.airbridge.relay.ui.SignalField
import com.airbridge.relay.ui.SignalForm
import com.airbridge.relay.ui.SignalTouch
import kotlinx.coroutines.*
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okio.BufferedSink
import okio.source
import java.io.IOException

/** Keep the URI grants in the receiving activity. Never accept a destination from an intent. */
class QuickShareActivity : ComponentActivity() {
    private var fileName by mutableStateOf("")
    private var sending by mutableStateOf(false)
    private var result by mutableStateOf("")
    private var completed by mutableIntStateOf(0)
    @Volatile private var connection: QuickConnection? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (intent.action !in setOf(Intent.ACTION_SEND, Intent.ACTION_SEND_MULTIPLE)) return finish()
        val uris = runCatching { sharedUris(intent) }.getOrElse { return finish() }
        val text = if (uris.isEmpty()) intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString() else null
        val count = uris.size + if (text.isNullOrBlank()) 0 else 1
        val peer = QuickDrop.peer.value
        setContent {
            AirBridgeTheme {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    Column(Modifier.safeDrawingPadding().padding(28.dp).verticalScroll(rememberScrollState()),
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                        Wordmark()
                        SignalField(
                            when {
                                sending -> SignalForm.BRIDGE
                                completed > 0 && completed == count -> SignalForm.ORB
                                else -> SignalForm.LISTEN
                            },
                            remember { SignalTouch() }, Modifier.fillMaxWidth().height(208.dp)
                        )
                        Text("跨设备快投", style = MaterialTheme.typography.headlineSmall)
                        Spacer(Modifier.height(10.dp))
                        if (peer == null) {
                            Text("请先在传输页扫码绑定电脑")
                            Spacer(Modifier.height(18.dp))
                            GlassButton("打开", { startActivity(Intent(this@QuickShareActivity, MainActivity::class.java)); finish() })
                        } else {
                            Text(peer.name, localize = false, color = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.height(12.dp))
                            if (fileName.isNotEmpty()) {
                                Text(fileName, localize = false, maxLines = 1,
                                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                            }
                            Text("$completed / $count", localize = false)
                            if (sending) LinearProgressIndicator(Modifier.fillMaxWidth().padding(vertical = 12.dp))
                            if (count == 0) Text("无法读取分享内容")
                            if (result.isNotEmpty()) Text(result)
                            Spacer(Modifier.height(18.dp))
                            if (count > 0 && completed < count) {
                                GlassButton("发送到电脑", {
                                    sending = true
                                    result = ""
                                    lifecycleScope.launch {
                                        try {
                                            withContext(Dispatchers.IO) { send(peer, uris, text, count) }
                                            result = "已发送"
                                        } catch (e: Exception) {
                                            result = "发送失败，请检查局域网和文件权限"
                                        } finally { sending = false }
                                    }
                                }, Modifier.fillMaxWidth(), enabled = !sending)
                            }
                        }
                        TextButton(onClick = { finish() }) { Text(if (completed == count) "完成" else "取消") }
                    }
                }
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun sharedUris(input: Intent): List<Uri> {
        val uris = if (input.action == Intent.ACTION_SEND_MULTIPLE)
            input.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM).orEmpty()
        else listOfNotNull(input.getParcelableExtra<Uri>(Intent.EXTRA_STREAM))
        val clip = input.clipData
        return if (uris.isNotEmpty() || clip == null) uris
        else (0 until clip.itemCount).mapNotNull { clip.getItemAt(it).uri }
    }

    private suspend fun send(peer: QuickLink, uris: List<Uri>, text: String?, count: Int) {
        val client = QuickConnection(peer, LanNetwork.localNetwork() ?: throw IOException())
        connection = client
        try {
            for (index in completed until count) {
                currentCoroutineContext().ensureActive()
                require(peer.key == QuickDrop.peer.value?.key)
                val uri = uris.getOrNull(index)
                var name = "AirBridge.txt"
                val body = if (uri == null) text!!.toRequestBody() else {
                    require(uri.scheme == "content" && uri.authority != "$packageName.fileprovider")
                    require(checkUriPermission(uri, Process.myPid(), Process.myUid(),
                        Intent.FLAG_GRANT_READ_URI_PERMISSION) == PackageManager.PERMISSION_GRANTED)
                    val columns = arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE)
                    val metadata = contentResolver.query(uri, columns, null, null, null)?.use { cursor ->
                        if (!cursor.moveToFirst()) return@use null
                        val label = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        val bytes = cursor.getColumnIndex(OpenableColumns.SIZE)
                        val length = if (bytes < 0 || cursor.isNull(bytes)) -1L else cursor.getLong(bytes)
                        (if (label >= 0) cursor.getString(label) else null) to length
                    }
                    name = metadata?.first ?: "AirBridge"
                    object : RequestBody() {
                        override fun contentLength() = metadata?.second?.takeIf { it >= 0 } ?: -1L
                        override fun contentType() = null
                        override fun isOneShot() = true
                        override fun writeTo(sink: BufferedSink) {
                            val input = contentResolver.openInputStream(uri) ?: throw IOException()
                            input.source().use { sink.writeAll(it) }
                        }
                    }
                }
                withContext(Dispatchers.Main) { fileName = name }
                client.request("push", mapOf("name" to TransferStorage.sanitizeName(name)), body).use {
                    if (!it.isSuccessful) throw IOException()
                }
                withContext(Dispatchers.Main) { completed = index + 1 }
            }
        } finally {
            client.close()
            connection = null
        }
    }

    override fun onDestroy() {
        connection?.close()
        super.onDestroy()
    }
}

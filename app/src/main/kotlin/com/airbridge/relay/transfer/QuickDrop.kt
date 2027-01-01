package com.airbridge.relay.transfer

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import android.webkit.MimeTypeMap
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.airbridge.relay.AirBridgeApp
import com.airbridge.relay.MainActivity
import com.airbridge.relay.R
import com.airbridge.relay.core.AppGraph
import com.airbridge.relay.i18n.AppLanguage
import com.airbridge.relay.util.ForegroundNotifications
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.IOException

private val emptyPost = ByteArray(0).toRequestBody()

// 电脑不在线 / 局域网不可用时按退避重试，避免每几秒反复建连接和搜索局域网耗电。
private val QUICK_RETRY_MILLIS = longArrayOf(1_500L, 3_000L, 6_000L, 12_000L, 30_000L, 60_000L)

internal object QuickDrop {
    private lateinit var app: AirBridgeApp
    private val prefs get() = app.getSharedPreferences("quick_device", Context.MODE_PRIVATE)
    val peer = MutableStateFlow<QuickLink?>(null)
    val enabled = MutableStateFlow(false)
    val online = MutableStateFlow(false)
    val progress = MutableStateFlow<TransferProgress?>(null)
    val latest = MutableStateFlow<List<TransferStorage.Saved>>(emptyList())
    val message = MutableStateFlow("")

    fun init(context: AirBridgeApp) {
        app = context
        with(prefs) {
            if (contains("key")) peer.value = QuickLink(
                getString("ip", "")!!, getInt("port", 0), getString("pin", "")!!,
                getString("name", "")!!, getString("key", "")!!
            )
            enabled.value = getBoolean("enabled", false)
        }
    }

    suspend fun pair(link: QuickLink) = withContext(Dispatchers.IO) {
        val client = QuickConnection(link, LanNetwork.localNetwork() ?: throw IOException())
        val key = QuickLink.newKey()
        try {
            client.request("claim", mapOf("name" to Build.MODEL), emptyPost, key).use {
                if (!it.isSuccessful) throw IOException()
            }
            val paired = link.copy(key = key)
            prefs.edit().putString("ip", link.ip).putInt("port", link.port)
                .putString("pin", link.pin).putString("name", link.name)
                .putString("key", key).putBoolean("enabled", true).apply()
            peer.value = paired
            enabled.value = true
            message.value = ""
        } finally {
            client.close()
        }
    }

    fun ensureRunning() {
        if (peer.value != null && enabled.value) {
            runCatching { ContextCompat.startForegroundService(app, Intent(app, QuickService::class.java)) }
                .onFailure { message.value = "无法启动快投，请重新开启" }
        }
    }

    fun enable(on: Boolean) {
        enabled.value = on
        prefs.edit().putBoolean("enabled", on).apply()
        message.value = ""
        if (on) ensureRunning() else {
            online.value = false
            app.stopService(Intent(app, QuickService::class.java))
        }
    }

    fun forget() {
        val old = peer.value
        enable(false)
        peer.value = null
        latest.value = emptyList()
        prefs.edit().clear().apply()
        if (old != null) com.airbridge.relay.core.AppGraph.scope.launch {
            val network = LanNetwork.localNetwork() ?: return@launch
            val connection = QuickConnection(old, network)
            try {
                connection.request("unlink", body = emptyPost).close()
            } catch (_: IOException) {
                // 离线时本机仍然立即撤销授权。电脑端可以单独移除旧手机。
            } finally { connection.close() }
        }
    }

    fun updateAddress(link: QuickLink) {
        if (peer.value?.key != link.key) return
        peer.value = link
        prefs.edit().putString("ip", link.ip).putInt("port", link.port).apply()
    }

    fun download(client: QuickConnection, item: JSONObject) {
        val id = item.getString("id")
        val name = TransferStorage.sanitizeName(item.getString("name"))
        val size = item.getLong("size")
        val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(name.substringAfterLast('.').lowercase())
            ?: "application/octet-stream"
        // 如果回执在断网时丢失，只需重发回执，不能再保存一份。
        if (prefs.getString("last", null) != id) {
            client.request("pull", mapOf("id" to id)).use { response ->
                if (!response.isSuccessful) return
                val body = response.body ?: throw IOException()
                require(size >= 0 && body.contentLength() == size)
                var sink: TransferStorage.Sink? = null
                try {
                    sink = TransferStorage.openSink(app, name, mime)
                    val input = body.byteStream()
                    val buf = ByteArray(128 * 1024)
                    var last = 0L
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        sink.write(buf, 0, n)
                        val now = android.os.SystemClock.elapsedRealtime()
                        if (now - last >= 100) {
                            progress.value = TransferProgress(name, sink.bytesWritten(), size)
                            last = now
                        }
                    }
                    check(sink.bytesWritten() == size && enabled.value && peer.value?.key == client.link.key)
                    val saved = sink.commit()
                    latest.value = (listOf(saved) + latest.value).take(12)
                    // 回执前持久化去重标记，防止进程重启造成重复下载。当前在 IO 线程。
                    prefs.edit().putString("last", id).commit()
                } catch (e: Exception) {
                    sink?.abort()
                    if (peer.value?.key == client.link.key && enabled.value) {
                        message.value = "接收失败，请检查网络和存储空间"
                        client.request("receipt", mapOf("id" to id, "ok" to "0"), emptyPost).close()
                    }
                    throw e
                } finally {
                    progress.value = null
                }
            }
        }
        client.request("receipt", mapOf("id" to id, "ok" to "1"), emptyPost).close()
    }
}

/** 用户在快投页授权后启动。独立于短信监听，可从常驻通知暂停。 */
class QuickService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @Volatile private var client: QuickConnection? = null
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        val pause = PendingIntent.getService(this, 791, Intent(this, QuickService::class.java).setAction("pause"), flags)
        val open = PendingIntent.getActivity(this, 792, Intent(this, MainActivity::class.java), flags)
        val notification = buildQuickNotification(open, pause, saved = null)
        startForeground(QUICK_NOTIFICATION_ID, notification)
        ForegroundNotifications.afterStart(this, QUICK_NOTIFICATION_ID)
        scope.launch { listen() }
        scope.launch {
            QuickDrop.latest.collect { files ->
                val saved = files.firstOrNull() ?: return@collect
                refreshQuickNotification(open, pause, saved)
            }
        }
        scope.launch {
            // 隐藏前台通知等设置变化时同步刷新
            AppGraph.settings.revision.collect {
                refreshQuickNotification(open, pause, QuickDrop.latest.value.firstOrNull())
            }
        }
    }

    private fun buildQuickNotification(
        open: PendingIntent,
        pause: PendingIntent,
        saved: TransferStorage.Saved?
    ): Notification {
        val builder = NotificationCompat.Builder(this, AirBridgeApp.CHANNEL_STATUS)
            .setSmallIcon(R.drawable.ic_stat_relay).setOngoing(true)
            .setContentIntent(open)
            .addAction(0, AppLanguage.translate("暂停接收"), pause)
        if (saved == null) {
            builder.setContentTitle("AirBridge · " + AppLanguage.translate("跨设备快投"))
                .setContentText(QuickDrop.peer.value?.name)
        } else {
            builder.setOnlyAlertOnce(true)
                .setContentTitle(AppLanguage.translate("已接收") + " · " + saved.name)
                .setContentText(saved.path)
        }
        return builder.build()
    }

    private fun refreshQuickNotification(
        open: PendingIntent,
        pause: PendingIntent,
        saved: TransferStorage.Saved?
    ) {
        ForegroundNotifications.refresh(
            this,
            QUICK_NOTIFICATION_ID,
            buildQuickNotification(open, pause, saved)
        )
    }

    private companion object {
        const val QUICK_NOTIFICATION_ID = 43877
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == "pause") QuickDrop.enable(false)
        if (!QuickDrop.enabled.value || QuickDrop.peer.value == null) {
            stopSelf()
            return START_NOT_STICKY
        }
        return START_STICKY
    }

    private suspend fun listen() {
        var failures = 0
        var noNetworkAttempts = 0
        while (currentCoroutineContext().isActive && QuickDrop.enabled.value) {
            val link = QuickDrop.peer.value ?: break
            val network = LanNetwork.localNetwork()
            if (network == null) {
                QuickDrop.online.value = false
                // 不在局域网（例如只用移动数据）时不要每 5 秒轮询一次
                delay(if (noNetworkAttempts == 0) 15_000L else 45_000L)
                noNetworkAttempts++
                continue
            }
            noNetworkAttempts = 0
            try {
                val connection = client?.takeIf { it.network == network && it.link == link }
                    ?: QuickConnection(link, network).also { client?.close(); client = it }
                val params = if (QuickDrop.online.value) emptyMap() else mapOf("hello" to "1")
                connection.request("next", params).use { response ->
                    currentCoroutineContext().ensureActive()
                    if (response.code == 403) {
                        QuickDrop.enable(false)
                        QuickDrop.message.value = "电脑已解除绑定，请重新扫码"
                        return
                    }
                    if (!response.isSuccessful) throw IOException()
                    val item = JSONObject(response.body!!.string())
                    QuickDrop.online.value = true
                    failures = 0
                    if (item.has("id")) {
                        QuickDrop.message.value = ""
                        QuickDrop.download(connection, item)
                    }
                }
            } catch (e: Exception) {
                currentCoroutineContext().ensureActive()
                QuickDrop.online.value = false
                client?.close()
                client = null
                failures++
                if (failures == 1 || failures % 6 == 0) link.discover(network)?.let(QuickDrop::updateAddress)
                delay(QUICK_RETRY_MILLIS[(failures - 1).coerceAtMost(QUICK_RETRY_MILLIS.lastIndex)])
            }
        }
    }

    override fun onDestroy() {
        scope.cancel()
        client?.close()
        QuickDrop.online.value = false
        super.onDestroy()
    }
}

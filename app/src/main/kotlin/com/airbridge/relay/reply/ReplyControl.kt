package com.airbridge.relay.reply

import android.content.Context
import com.airbridge.relay.core.AppGraph
import com.airbridge.relay.send.Http
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.util.concurrent.TimeUnit

/**
 * 发送端的远程回复监听：只在发送端开启「远程回复」且 ntfy 通道可用时连接 `<topic>-reply`。
 *
 * 收到指令后解密、校验时间戳与 nonce、匹配本机最近发送的消息，再交给 [DirectReply] 通过原通知
 * 快捷回复提交；无论成功失败都会发一条加密回执，让接收端能显示明确的处理结果。
 */
internal object ReplyControl {
    private const val EVENT_MESSAGE = "message"
    private const val RECONNECT_DELAY_MILLIS = 3_000L

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(0, TimeUnit.MILLISECONDS)
            .pingInterval(30, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Any()
    private var generation = 0L
    private var currentKey = ""
    private var socket: WebSocket? = null

    @Serializable
    private data class ControlMessage(
        val id: String = "",
        val event: String = "",
        val topic: String = "",
        val message: String = "",
        val tags: List<String> = emptyList()
    )

    /** 设置变化或服务启动时调用：不满足条件就断开，配置没变就不重连。 */
    fun apply(context: Context) {
        val app = context.applicationContext
        val settings = AppGraph.settings
        val channel = settings.channel("ntfy")
        val topic = channel.params["topic"].orEmpty().trim()
        val server = ReplyProtocol.normalizeServer(channel.params["server"].orEmpty())
        val token = channel.params["token"].orEmpty().trim()
        val enabled = !settings.receiverRole && settings.remoteReplyEnabled &&
            settings.listening && channel.enabled && topic.isNotBlank()
        val key = "$enabled|$server|$topic|$token"
        synchronized(lock) {
            if (!enabled) {
                stopLocked()
                return
            }
            if (key == currentKey && socket != null) return
            stopLocked()
            currentKey = key
            connectLocked(app, server, topic, token)
        }
    }

    fun stop() {
        synchronized(lock) { stopLocked() }
    }

    private fun stopLocked() {
        generation++
        currentKey = ""
        runCatching { socket?.close(1000, "stop") }
        socket = null
    }

    private fun connectLocked(app: Context, server: String, topic: String, token: String) {
        val gen = ++generation
        val controlTopic = ReplyProtocol.controlTopic(topic)
        val request = Request.Builder()
            .url(ReplyProtocol.webSocketUrl(server, controlTopic))
            .apply { if (token.isNotBlank()) header("Authorization", "Bearer $token") }
            .build()
        socket = client.newWebSocket(request, object : WebSocketListener() {
            override fun onMessage(webSocket: WebSocket, text: String) {
                if (gen != generation) return
                handleMessage(app, server, topic, token, text)
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                reconnect(app, gen, server, topic, token)
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                reconnect(app, gen, server, topic, token)
            }
        })
    }

    private fun reconnect(app: Context, gen: Long, server: String, topic: String, token: String) {
        synchronized(lock) {
            if (gen != generation) return
            socket = null
        }
        scope.launch {
            delay(RECONNECT_DELAY_MILLIS)
            synchronized(lock) {
                if (gen != generation) return@launch
                connectLocked(app, server, topic, token)
            }
        }
    }

    private fun handleMessage(
        app: Context,
        server: String,
        topic: String,
        token: String,
        text: String
    ) {
        val message = runCatching { json.decodeFromString<ControlMessage>(text) }.getOrNull() ?: return
        if (message.event != EVENT_MESSAGE) return
        if (message.tags.none { it.equals(ReplyProtocol.TAG_COMMAND, ignoreCase = true) }) return
        val key = ReplyProtocol.deriveKey(server, topic, token)
        val command = ReplyProtocol.decryptCommand(message.message.trim(), key) ?: return
        val now = System.currentTimeMillis()
        if (!ReplyProtocol.validCommand(command, now)) return
        if (!ReplyStore.acceptNonce(app, command.nonce, now)) return

        val target = ReplyStore.find(app, command.messageId)
        val outcome = if (target == null) {
            DirectReply.Outcome(false, ReplyProtocol.REASON_EXPIRED)
        } else {
            DirectReply.execute(app, target, command.text.trim().take(ReplyProtocol.MAX_TEXT_LENGTH))
        }
        scope.launch {
            publishAck(server, topic, token, key, command.nonce, outcome)
        }
    }

    private suspend fun publishAck(
        server: String,
        topic: String,
        token: String,
        key: ByteArray,
        forNonce: String,
        outcome: DirectReply.Outcome
    ) {
        val envelope = ReplyProtocol.encryptAck(
            ReplyAck(forNonce = forNonce, ok = outcome.ok, reason = outcome.reason),
            key
        )
        val headers = buildMap {
            put("Tags", ReplyProtocol.TAG_ACK)
            if (token.isNotBlank()) put("Authorization", "Bearer $token")
        }
        Http.postText(
            ReplyProtocol.publishUrl(server, ReplyProtocol.controlTopic(topic)),
            envelope,
            headers
        )
    }
}

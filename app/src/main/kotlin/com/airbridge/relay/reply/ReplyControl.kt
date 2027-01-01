package com.airbridge.relay.reply

import android.content.Context
import android.util.Base64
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
 * 发送端的远程回复监听：只在发送端开启「远程回复」且通道可用时连接对应控制主题。
 *
 * 支持两条链路：
 * - ntfy 通道：`<topic>-reply`，密钥由服务器地址、主题和 token 派生；
 * - 电脑端通道：`<电脑端topic>-reply`，直接使用扫码配对得到的 32 字节密钥。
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
    private val links = LinkedHashMap<String, Link>()

    @Serializable
    private data class ControlMessage(
        val id: String = "",
        val event: String = "",
        val topic: String = "",
        val message: String = "",
        val tags: List<String> = emptyList()
    )

    private data class LinkSpec(
        val id: String,
        val server: String,
        val topic: String,
        val token: String,
        val key: ByteArray
    ) {
        fun sameAs(other: LinkSpec): Boolean =
            id == other.id && server == other.server && topic == other.topic &&
                token == other.token && key.contentEquals(other.key)
    }

    private class Link(val spec: LinkSpec) {
        var generation = 0L
        var socket: WebSocket? = null
    }

    /** 设置变化或服务启动时调用：不满足条件就断开，配置没变就不重连。 */
    fun apply(context: Context) {
        val app = context.applicationContext
        val desired = desiredLinks()
        synchronized(lock) {
            val keep = desired.map { it.id }.toSet()
            links.keys.filter { it !in keep }.forEach { id ->
                links.remove(id)?.let { closeLocked(it) }
            }
            for (spec in desired) {
                val existing = links[spec.id]
                if (existing != null && existing.spec.sameAs(spec) && existing.socket != null) continue
                if (existing != null) {
                    links.remove(spec.id)
                    closeLocked(existing)
                }
                val link = Link(spec)
                links[spec.id] = link
                connectLocked(app, link)
            }
        }
    }

    fun stop() {
        synchronized(lock) {
            links.values.forEach { closeLocked(it) }
            links.clear()
        }
    }

    private fun desiredLinks(): List<LinkSpec> {
        val settings = AppGraph.settings
        if (settings.receiverRole || !settings.remoteReplyEnabled || !settings.listening) return emptyList()
        val out = ArrayList<LinkSpec>(2)

        val ntfy = settings.channel("ntfy")
        val ntfyTopic = ntfy.params["topic"].orEmpty().trim()
        if (ntfy.enabled && ntfyTopic.isNotBlank()) {
            val server = ReplyProtocol.normalizeServer(ntfy.params["server"].orEmpty())
            val token = ntfy.params["token"].orEmpty().trim()
            out += LinkSpec("ntfy", server, ntfyTopic, token, ReplyProtocol.deriveKey(server, ntfyTopic, token))
        }

        val desktop = settings.channel("desktop")
        val desktopTopic = desktop.params["topic"].orEmpty().trim()
        val desktopServer = desktop.params["server"].orEmpty().trim()
        if (desktop.enabled && desktopTopic.isNotBlank() && desktopServer.startsWith("https://")) {
            val key = runCatching {
                Base64.decode(desktop.params["key"].orEmpty().trim(), Base64.DEFAULT)
            }.getOrNull()
            if (key != null && key.size == 32) {
                out += LinkSpec(
                    id = "desktop",
                    server = ReplyProtocol.normalizeServer(desktopServer),
                    topic = desktopTopic,
                    token = desktop.params["token"].orEmpty().trim(),
                    key = key
                )
            }
        }
        return out
    }

    private fun closeLocked(link: Link) {
        link.generation++
        runCatching { link.socket?.close(1000, "stop") }
        link.socket = null
    }

    private fun connectLocked(app: Context, link: Link) {
        val gen = ++link.generation
        val spec = link.spec
        val request = Request.Builder()
            .url(ReplyProtocol.webSocketUrl(spec.server, ReplyProtocol.controlTopic(spec.topic)))
            .apply { if (spec.token.isNotBlank()) header("Authorization", "Bearer ${spec.token}") }
            .build()
        link.socket = client.newWebSocket(request, object : WebSocketListener() {
            override fun onMessage(webSocket: WebSocket, text: String) {
                if (!isCurrent(link, gen)) return
                handleMessage(app, spec, text)
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                reconnect(app, link, gen)
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                reconnect(app, link, gen)
            }
        })
    }

    private fun isCurrent(link: Link, gen: Long): Boolean = synchronized(lock) {
        links[link.spec.id] === link && link.generation == gen
    }

    private fun reconnect(app: Context, link: Link, gen: Long) {
        synchronized(lock) {
            if (links[link.spec.id] !== link || link.generation != gen) return
            link.socket = null
        }
        scope.launch {
            delay(RECONNECT_DELAY_MILLIS)
            synchronized(lock) {
                if (links[link.spec.id] !== link || link.generation != gen) return@launch
                connectLocked(app, link)
            }
        }
    }

    private fun handleMessage(app: Context, spec: LinkSpec, text: String) {
        val message = runCatching { json.decodeFromString<ControlMessage>(text) }.getOrNull() ?: return
        if (message.event != EVENT_MESSAGE) return
        if (message.tags.none { it.equals(ReplyProtocol.TAG_COMMAND, ignoreCase = true) }) return
        val command = ReplyProtocol.decryptCommand(message.message.trim(), spec.key) ?: return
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
            publishAck(spec, command.nonce, outcome)
        }
    }

    private suspend fun publishAck(
        spec: LinkSpec,
        forNonce: String,
        outcome: DirectReply.Outcome
    ) {
        val envelope = ReplyProtocol.encryptAck(
            ReplyAck(forNonce = forNonce, ok = outcome.ok, reason = outcome.reason),
            spec.key
        )
        val headers = buildMap {
            put("Tags", ReplyProtocol.TAG_ACK)
            if (spec.token.isNotBlank()) put("Authorization", "Bearer ${spec.token}")
        }
        Http.postText(
            ReplyProtocol.publishUrl(spec.server, ReplyProtocol.controlTopic(spec.topic)),
            envelope,
            headers
        )
    }
}

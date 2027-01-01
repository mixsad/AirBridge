package com.airbridge.relay.send

import android.content.Context
import android.util.Base64
import com.airbridge.relay.core.AppGraph
import com.airbridge.relay.core.EventType
import com.airbridge.relay.core.RelayEvent
import com.airbridge.relay.data.ChannelConfig
import com.airbridge.relay.reply.ReplyProtocol
import com.airbridge.relay.reply.ReplyStore
import com.airbridge.relay.reply.ReplyTarget
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * AirBridge 桌面端通道：手机端把消息做成加密 JSON，再通过 ntfy 公共主题转发。
 * 电脑端用同一个配对密钥解密，ntfy 只能看到密文。
 */
class DesktopSender : Sender {

    override val id = "desktop"
    override val displayName = "电脑端"
    override val description = "扫码配对，在电脑上同时接收消息"

    override fun params(): List<ParamSpec> = emptyList()

    override fun guide() = listOf(
        GuideStep("在电脑上打开 AirBridge 桌面端，页面会显示二维码。"),
        GuideStep("点下方「扫码配对」，对准电脑屏幕上的二维码。")
    )

    override fun tip() = "配对成功后会自动启用；电脑端和主力机可以同时接收消息。"

    override fun isConfigured(config: ChannelConfig): Boolean {
        val server = config.params["server"].orEmpty()
        val topic = config.params["topic"].orEmpty()
        val key = config.params["key"].orEmpty()
        if (!server.startsWith("https://") || topic.isBlank() || key.isBlank()) return false
        val keyBytes = runCatching { Base64.decode(key, Base64.DEFAULT) }.getOrNull() ?: return false
        return keyBytes.size == 32
    }

    override suspend fun send(context: Context, event: RelayEvent, config: ChannelConfig): SendResult {
        if (!isConfigured(config)) return SendResult.Err("请先扫码配对电脑")
        val server = config.params["server"].orEmpty().trimEnd('/')
        val topic = config.params["topic"].orEmpty()
        val keyBytes = Base64.decode(config.params["key"].orEmpty(), Base64.DEFAULT)
        val token = config.params["token"].orEmpty()
        val replyable = wantsReply(event)

        val plain = fitPlain(
            if (event.liveImage() != null) event.copy(body = withImageMarker(event.body, true)) else event,
            replyable
        )

        val envelope = runCatching {
            val iv = ByteArray(12).also { SecureRandom().nextBytes(it) }
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(keyBytes, "AES"), GCMParameterSpec(128, iv))
            val encrypted = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
            buildJsonObject {
                put("airbridge", 1)
                put("iv", Base64.encodeToString(iv, Base64.NO_WRAP))
                put("data", Base64.encodeToString(encrypted, Base64.NO_WRAP))
            }.toString()
        }.getOrElse { return SendResult.Err(it.message ?: "加密失败") }

        // ntfy 只看到随机主题和密文；标题、优先级和标签都不携带真实内容。
        val payload = buildJsonObject {
            put("topic", topic)
            put("title", "AirBridge")
            put("message", envelope)
            put("priority", 3)
            put("tags", buildJsonArray { add(JsonPrimitive("airbridge")) })
        }

        val headers = if (token.isNotBlank()) mapOf("Authorization" to "Bearer $token") else emptyMap()
        val result = Http.postJson(server, payload.toString(), headers)
        if (result.ok) {
            rememberReply(context, event, result.body, replyable)
            return SendResult.Ok
        }
        return SendResult.Err(result.describe())
    }

    private fun wantsReply(event: RelayEvent): Boolean =
        AppGraph.settings.remoteReplyEnabled && event.replyable &&
            (event.type == EventType.SMS || event.type == EventType.NOTIFICATION)

    private fun rememberReply(context: Context, event: RelayEvent, responseBody: String, enabled: Boolean) {
        if (!enabled) return
        val id = ReplyProtocol.messageId(responseBody) ?: return
        ReplyStore.remember(
            context.applicationContext,
            ReplyTarget(
                messageId = id,
                type = event.type.wire,
                source = event.source,
                title = event.title,
                body = event.body.take(200),
                notificationKey = event.notificationKey,
                createdAt = System.currentTimeMillis()
            )
        )
    }

    private fun buildPlain(event: RelayEvent, title: String, body: String, replyable: Boolean): String =
        buildJsonObject {
            put("v", 1)
            put("type", event.type.wire)
            put("source", event.source)
            put("title", title)
            put("body", body)
            put("code", event.code?.let { JsonPrimitive(it) } ?: JsonPrimitive(null as String?))
            put("simSlot", event.simSlot)
            put("timestamp", event.timestamp)
            if (replyable) put("replyable", true)
        }.toString()

    private fun plainBytes(event: RelayEvent, title: String, body: String, replyable: Boolean): Int =
        buildPlain(event, title, body, replyable).toByteArray(Charsets.UTF_8).size

    /**
     * ntfy 单条 message 上限约 4KB：AES-GCM + Base64 会把正文放大约 1.5 倍，
     * 超长短信/通知先截断正文（保留标题），避免整条消息被公共服务器拒绝。
     */
    private fun fitPlain(event: RelayEvent, replyable: Boolean): String {
        var title = event.title
        while (title.length > 1 && plainBytes(event, title, "", replyable) > MAX_PLAIN_BYTES) {
            title = title.dropLast(1)
        }
        val body = event.body
        if (plainBytes(event, title, body, replyable) <= MAX_PLAIN_BYTES) {
            return buildPlain(event, title, body, replyable)
        }
        var low = 0
        var high = body.length
        while (low < high) {
            val mid = (low + high + 1) / 2
            val candidate = if (mid < body.length) "${body.substring(0, mid)}…" else body
            if (plainBytes(event, title, candidate, replyable) <= MAX_PLAIN_BYTES) low = mid else high = mid - 1
        }
        val kept = body.substring(0, low).trimEnd()
        val clipped = if (low < body.length) "$kept…" else kept
        return buildPlain(event, title, clipped, replyable)
    }

    private companion object {
        const val MAX_PLAIN_BYTES = 2800
    }
}

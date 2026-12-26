package com.airbridge.relay.send

import android.content.Context
import android.util.Base64
import com.airbridge.relay.core.EventType
import com.airbridge.relay.core.RelayEvent
import com.airbridge.relay.data.ChannelConfig
import com.airbridge.relay.util.ImageStore
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/** 通用 Webhook：POST JSON，可选 HMAC-SHA256 签名（X-AirBridge-Signature）。 */
class WebhookSender : Sender {

    override val id = "webhook"
    override val displayName = "自定义 Webhook"
    override val description = "POST JSON 到你自己的服务（仅支持 https）"

    override fun params() = listOf(
        ParamSpec("url", "URL", "https://example.com/hook"),
        ParamSpec("secret", "签名密钥", "可留空；填写后请求带签名头", required = false, secret = true)
    )

    override fun guide() = listOf(
        GuideStep("准备一个 https 地址，AirBridge 会往它 POST JSON。"),
        GuideStep("填到「URL」；想校验来源就填「签名密钥」。"),
        GuideStep("点「测试」，看你的服务有没有收到。")
    )

    override fun tip() = "JSON 字段：type、source、title、body、code、simSlot、timestamp。" +
        "签名头 X-AirBridge-Signature = sha256= 加上 HMAC-SHA256(密钥, \"时间戳.请求体\") 的十六进制。"

    override suspend fun send(context: Context, event: RelayEvent, config: ChannelConfig): SendResult {
        val rawUrl = config.params["url"].orEmpty().trim()
        if (!rawUrl.startsWith("https://")) return SendResult.Err("只支持 https 地址")

        val barkKey = barkCompatKey(rawUrl)
        val url: String
        val body: String
        if (barkKey != null) {
            // 填成了 Bark 的兼容推送地址（/KEY/title/body 或 /KEY/push）：
            // Bark 服务端会优先用路径里的 title/body/push 覆盖 JSON，改走标准 /push JSON 接口。
            val urlBuilder = rawUrl.toHttpUrlOrNull()!!.newBuilder()
                .encodedPath("/push")
                .query(null)
                .fragment(null)
            url = urlBuilder.build().toString()
            val urgent = event.code != null || event.type == EventType.CALL || event.type == EventType.MISSED_CALL
            body = buildJsonObject {
                put("device_key", barkKey)
                put("title", event.title.ifBlank { "AirBridge" })
                put(
                    "body",
                    withImageMarker(
                        event.body.ifBlank { "收到一条通知，请在手机上查看" },
                        event.liveImage() != null
                    )
                )
                put("group", "airbridge-${event.type.wire}")
                put("level", if (urgent) "timeSensitive" else "active")
                put("isArchive", "1")
                event.code?.let {
                    put("automaticallyCopy", "1")
                    put("copy", it)
                }
            }.toString()
        } else {
            url = rawUrl
            body = buildJsonObject {
                put("type", event.type.wire)
                put("source", event.source)
                put("title", event.title)
                put("body", event.body)
                put("code", event.code?.let { JsonPrimitive(it) } ?: JsonPrimitive(null as String?))
                put("simSlot", event.simSlot)
                put("timestamp", event.timestamp)
                event.liveImage()?.let { image ->
                    val bytes = ImageStore.readBytes(image)
                    if (bytes != null && bytes.isNotEmpty()) {
                        put("image", buildJsonObject {
                            put("name", image.name)
                            put("mime", image.mime)
                            put("width", image.width)
                            put("height", image.height)
                            put("animated", image.animated)
                            put("size", bytes.size)
                            put("base64", Base64.encodeToString(bytes, Base64.NO_WRAP))
                        })
                    }
                }
            }.toString()
        }

        val secret = config.params["secret"].orEmpty()
        val headers = if (secret.isBlank()) emptyMap() else {
            val timestamp = System.currentTimeMillis().toString()
            mapOf(
                "X-AirBridge-Timestamp" to timestamp,
                "X-AirBridge-Signature" to "sha256=" + Sign.hmacSha256Hex(secret, "$timestamp.$body")
            )
        }

        val result = Http.postJson(url, body, headers)
        return if (result.ok) SendResult.Ok else SendResult.Err(result.describe())
    }

    /**
     * 识别误填成 Webhook 的 Bark 兼容推送地址：
     * 路径里带 title/body/subtitle 占位段，或以 /push 结尾，返回其中的 Device Key。
     */
    private fun barkCompatKey(rawUrl: String): String? {
        val url = rawUrl.toHttpUrlOrNull() ?: return null
        val segments = url.pathSegments.filter { it.isNotBlank() }
        if (segments.isEmpty()) return null
        val officialHost = url.host.equals("api.day.app", ignoreCase = true)
        if (segments.size < 2 && !officialHost) return null
        val hasPlaceholder = segments.any {
            it.equals("title", ignoreCase = true) ||
                it.equals("body", ignoreCase = true) ||
                it.equals("subtitle", ignoreCase = true)
        }
        val endsWithPush = segments.last().equals("push", ignoreCase = true)
        if (!hasPlaceholder && !endsWithPush && !officialHost) return null
        val key = segments.first()
        if (key.equals("push", ignoreCase = true) || key.equals("title", ignoreCase = true) ||
            key.equals("body", ignoreCase = true) || key.equals("subtitle", ignoreCase = true)
        ) return null
        return key
    }
}

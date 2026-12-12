package com.airbridge.relay.send

import android.content.Context
import com.airbridge.relay.core.RelayEvent
import com.airbridge.relay.data.ChannelConfig
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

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
        val url = config.params["url"].orEmpty()
        if (!url.startsWith("https://")) return SendResult.Err("只支持 https 地址")

        val body = buildJsonObject {
            put("type", event.type.wire)
            put("source", event.source)
            put("title", event.title)
            put("body", event.body)
            put("code", event.code?.let { JsonPrimitive(it) } ?: JsonPrimitive(null as String?))
            put("simSlot", event.simSlot)
            put("timestamp", event.timestamp)
        }.toString()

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
}

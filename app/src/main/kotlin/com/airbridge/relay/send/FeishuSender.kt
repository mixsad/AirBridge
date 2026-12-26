package com.airbridge.relay.send

import android.content.Context
import com.airbridge.relay.core.RelayEvent
import com.airbridge.relay.data.ChannelConfig
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** 飞书自定义机器人。 */
class FeishuSender : Sender {

    override val id = "feishu"
    override val displayName = "飞书机器人"
    override val description = "飞书群自定义机器人 Webhook"

    override fun params() = listOf(
        ParamSpec("webhook", "Webhook 地址", "https://open.feishu.cn/open-apis/bot/v2/hook/..."),
        ParamSpec("secret", "签名密钥", "机器人安全设置里的签名校验，可留空", required = false, secret = true)
    )

    override fun guide() = listOf(
        GuideStep("在飞书里建一个只有你自己的群，或者用现有群。"),
        GuideStep(
            "群设置 → 群机器人 → 添加机器人 → 选「自定义机器人」，起个名字。",
            "官方图文教程",
            "https://open.feishu.cn/document/client-docs/bot-v3/add-custom-bot"
        ),
        GuideStep("复制生成的 Webhook 地址，粘贴到下面。"),
        GuideStep("安全设置建议选「签名校验」，把密钥填到「签名密钥」。")
    )

    override fun tip() = "密钥前后不要有空格。测试提示 sign match fail，多半是密钥填错或带了空格。"

    override suspend fun send(context: Context, event: RelayEvent, config: ChannelConfig): SendResult {
        val url = config.params["webhook"].orEmpty()
        val secret = config.params["secret"].orEmpty()

        val payload = buildJsonObject {
            put("msg_type", "text")
            put("content", buildJsonObject { put("text", "${event.title}\n${withImageMarker(event.body, event.liveImage() != null)}") })
            if (secret.isNotBlank()) {
                val timestamp = System.currentTimeMillis() / 1000
                put("timestamp", timestamp.toString())
                // 飞书的签名算法：把 "时间戳\n密钥" 当作 HMAC 的 key，消息体为空
                put("sign", Sign.hmacSha256Base64("$timestamp\n$secret", ""))
            }
        }

        val result = Http.postJson(url, payload.toString())
        if (!result.ok) return SendResult.Err(result.describe())
        val code = Sign.jsonInt(result.body, "code")
        return if (code == null || code == 0) SendResult.Ok
        else SendResult.Err("飞书返回 ${result.body.take(120)}")
    }
}

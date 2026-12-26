package com.airbridge.relay.send

import android.content.Context
import com.airbridge.relay.core.RelayEvent
import com.airbridge.relay.data.ChannelConfig
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** 钉钉自定义机器人（支持加签）。 */
class DingTalkSender : Sender {

    override val id = "dingtalk"
    override val displayName = "钉钉机器人"
    override val description = "钉钉群自定义机器人 Webhook"

    override fun params() = listOf(
        ParamSpec("webhook", "Webhook 地址", "https://oapi.dingtalk.com/robot/send?access_token=..."),
        ParamSpec("secret", "加签密钥", "机器人安全设置里的加签密钥，可留空", required = false, secret = true)
    )

    override fun guide() = listOf(
        GuideStep("在钉钉里建一个只有你自己的群。"),
        GuideStep(
            "群设置 → 智能群助手 → 添加机器人 → 自定义（通过 Webhook 接入）。",
            "官方图文教程",
            "https://open.dingtalk.com/document/dingstart/custom-bot-creation-and-installation"
        ),
        GuideStep(
            "安全设置勾选「加签」，复制密钥填到「加签密钥」。",
            "加签说明",
            "https://open.dingtalk.com/document/dingstart/customize-robot-security-settings"
        ),
        GuideStep("复制 Webhook 地址，粘贴到下面。")
    )

    override fun tip() = "地址和加签密钥要配套，缺一个或对不上会报 sign not match。"

    override suspend fun send(context: Context, event: RelayEvent, config: ChannelConfig): SendResult {
        val webhook = config.params["webhook"].orEmpty()
        val secret = config.params["secret"].orEmpty()

        val url = if (secret.isBlank()) webhook else {
            val timestamp = System.currentTimeMillis()
            val sign = Sign.hmacSha256Base64(secret, "$timestamp\n$secret")
            "$webhook&timestamp=$timestamp&sign=${Sign.urlEncode(sign)}"
        }

        val payload = buildJsonObject {
            put("msgtype", "text")
            put("text", buildJsonObject { put("content", "${event.title}\n${withImageMarker(event.body, event.liveImage() != null)}") })
        }

        val result = Http.postJson(url, payload.toString())
        if (!result.ok) return SendResult.Err(result.describe())
        val code = Sign.jsonInt(result.body, "errcode")
        return if (code == null || code == 0) SendResult.Ok
        else SendResult.Err("钉钉返回 ${result.body.take(120)}")
    }
}

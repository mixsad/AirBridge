package com.airbridge.relay.send

import android.content.Context
import com.airbridge.relay.core.RelayEvent
import com.airbridge.relay.data.ChannelConfig
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** 企业微信群机器人。 */
class WeComSender : Sender {

    override val id = "wecom"
    override val displayName = "企业微信机器人"
    override val description = "企业微信群机器人 Webhook"

    override fun params() = listOf(
        ParamSpec("webhook", "Webhook 地址", "https://qyapi.weixin.qq.com/cgi-bin/webhook/send?key=...")
    )

    override fun guide() = listOf(
        GuideStep("在企业微信里建一个只有你自己的群。"),
        GuideStep(
            "群聊右上角 ··· → 添加群机器人 → 新建机器人。",
            "官方说明",
            "https://developer.work.weixin.qq.com/document/path/91770"
        ),
        GuideStep("复制 Webhook 地址，粘贴到下面。")
    )

    override fun tip() = "企业微信群机器人不支持签名校验，地址泄露就等于别人能往群里发消息，别公开分享。"

    override suspend fun send(context: Context, event: RelayEvent, config: ChannelConfig): SendResult {
        val payload = buildJsonObject {
            put("msgtype", "text")
            put("text", buildJsonObject { put("content", "${event.title}\n${event.body}") })
        }

        val result = Http.postJson(config.params["webhook"].orEmpty(), payload.toString())
        if (!result.ok) return SendResult.Err(result.describe())
        val code = Sign.jsonInt(result.body, "errcode")
        return if (code == null || code == 0) SendResult.Ok
        else SendResult.Err("企业微信返回 ${result.body.take(120)}")
    }
}

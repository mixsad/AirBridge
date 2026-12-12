package com.airbridge.relay.send

import android.content.Context
import com.airbridge.relay.core.RelayEvent
import com.airbridge.relay.data.ChannelConfig
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** Telegram Bot。 */
class TelegramSender : Sender {

    override val id = "telegram"
    override val displayName = "Telegram"
    override val description = "Telegram Bot 推送（需要能访问 Telegram）"

    override fun params() = listOf(
        ParamSpec("token", "Bot Token", "BotFather 给的 token", secret = true),
        ParamSpec("chat_id", "Chat ID", "接收消息的会话 id"),
        ParamSpec("api_base", "API 地址", "默认 https://api.telegram.org，可填反代地址", required = false)
    )

    override fun guide() = listOf(
        GuideStep(
            "在 Telegram 里搜索 @BotFather，发送 /newbot，按提示起名，拿到 token。",
            "打开 @BotFather",
            "https://t.me/BotFather"
        ),
        GuideStep("给你的机器人随便发一条消息（不发它没法给你发）。"),
        GuideStep(
            "搜索 @userinfobot，它会回复你的 chat id，复制填到「Chat ID」。",
            "打开 @userinfobot",
            "https://t.me/userinfobot"
        )
    )

    override fun tip() = "Chat ID 是一串数字，不是 @用户名。访问不了 api.telegram.org 时，在「API 地址」填反代地址。"

    override suspend fun send(context: Context, event: RelayEvent, config: ChannelConfig): SendResult {
        val token = config.params["token"].orEmpty()
        val base = config.params["api_base"].orEmpty().ifBlank { "https://api.telegram.org" }.trimEnd('/')

        val payload = buildJsonObject {
            put("chat_id", config.params["chat_id"].orEmpty())
            put("text", "${event.title}\n${event.body}")
            put("disable_web_page_preview", true)
        }

        val result = Http.postJson("$base/bot$token/sendMessage", payload.toString())
        if (!result.ok) return SendResult.Err(result.describe())
        return if (Sign.jsonBool(result.body, "ok") == true) SendResult.Ok
        else SendResult.Err("Telegram 返回 ${result.body.take(120)}")
    }
}

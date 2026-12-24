package com.airbridge.relay.send

import com.airbridge.relay.data.SettingsRepository

object SenderRegistry {

    private val senders: List<Sender> = listOf(
        BarkSender(),
        FeishuSender(),
        WeComSender(),
        DingTalkSender(),
        TelegramSender(),
        NtfySender(),
        DesktopSender(),
        EmailSender(),
        WebhookSender()
    )

    fun all(): List<Sender> = senders

    /** 已启用且配置完整的通道。 */
    fun enabled(settings: SettingsRepository): List<Sender> = senders.filter { sender ->
        val config = settings.channel(sender.id)
        config.enabled && sender.isConfigured(config)
    }
}

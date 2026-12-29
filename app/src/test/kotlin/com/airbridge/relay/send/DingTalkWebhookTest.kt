package com.airbridge.relay.send

import org.junit.Assert.assertEquals
import org.junit.Test

class DingTalkWebhookTest {
    private val token = "f938dc68f8b5895ca5f60289c8b60d83f938dc68f8b5895ca5f60289c8b60d83"
    private val webhook = "https://oapi.dingtalk.com/robot/send?access_token=$token"

    @Test fun bareAccessTokenIsExpanded() {
        assertEquals(webhook, DingTalkSender.normalizeWebhook(token))
        assertEquals(webhook, DingTalkSender.normalizeWebhook("  $token \n"))
        assertEquals(webhook, DingTalkSender.normalizeWebhook("\"$token\""))
        assertEquals(webhook, DingTalkSender.normalizeWebhook("`$token`"))
        assertEquals(webhook, DingTalkSender.normalizeWebhook("\uFEFF\u200B$token\u200B\u00A0"))
    }

    @Test fun partialAndFullWebhookUrls() {
        assertEquals(webhook, DingTalkSender.normalizeWebhook(webhook))
        assertEquals(webhook, DingTalkSender.normalizeWebhook("oapi.dingtalk.com/robot/send?access_token=$token"))
        assertEquals(webhook, DingTalkSender.normalizeWebhook("access_token=$token"))
        assertEquals(webhook, DingTalkSender.normalizeWebhook("?access_token=$token"))
        assertEquals(webhook, DingTalkSender.normalizeWebhook("Webhook 地址：$webhook。"))
        assertEquals(webhook, DingTalkSender.normalizeWebhook("$webhook&timestamp=123&sign=abc"))
        assertEquals(webhook, DingTalkSender.normalizeWebhook("HTTPS://oapi.dingtalk.com/robot/send?access_token=$token"))
    }

    @Test fun genericWebhookOnCustomHostIsKept() {
        val custom = "https://bot.example.com/robot/send?access_token=$token"
        assertEquals(custom, DingTalkSender.normalizeWebhook(custom))
    }

    @Test fun invalidTextIsLeftAloneForFriendlyError() {
        assertEquals("", DingTalkSender.normalizeWebhook("   "))
        assertEquals("不是地址", DingTalkSender.normalizeWebhook("不是地址"))
        assertEquals("https://oapi.dingtalk.com/robot/send", DingTalkSender.normalizeWebhook("https://oapi.dingtalk.com/robot/send"))
    }
}

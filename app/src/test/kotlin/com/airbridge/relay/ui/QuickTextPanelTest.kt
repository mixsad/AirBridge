package com.airbridge.relay.ui

import com.airbridge.relay.core.EventType
import com.airbridge.relay.core.RelayEvent
import com.airbridge.relay.core.RuleEngine
import com.airbridge.relay.data.Rules
import com.airbridge.relay.send.SenderRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class QuickTextPanelTest {

    @Test fun directChannelsComeFirst() {
        val ordered = orderTextChannels(SenderRegistry.all()).map { it.id }
        assertEquals(listOf("bark", "ntfy", "desktop"), ordered.take(3))
        assertEquals(SenderRegistry.all().size, ordered.size)
        assertEquals(listOf("feishu", "wecom", "dingtalk", "telegram", "email", "webhook"), ordered.drop(3))
    }

    @Test fun textEventUsesTextTypeAndTrimmedBody() {
        val event = textRelayEvent("  验证码 123456  ")
        assertEquals(EventType.TEXT, event.type)
        assertEquals("text", event.source)
        assertEquals("验证码 123456", event.body)
        assertEquals("文字消息", event.title)
    }

    @Test fun textWireRoundTrips() {
        assertEquals(EventType.TEXT, EventType.fromWire("text"))
    }

    @Test fun manualTextBypassesForwardingFilters() {
        val event = RelayEvent(EventType.TEXT, "text", "文字消息", "你好")
        val strict = Rules(
            smsEnabled = false,
            notificationEnabled = false,
            callEnabled = false,
            quietHoursEnabled = true,
            quietStartMinute = 0,
            quietEndMinute = 23 * 60 + 59,
            smsKeywordExclude = listOf("你好"),
            notificationKeywordEnabled = true,
            notificationKeywordExclude = listOf("你好")
        )
        assertNotNull(RuleEngine.evaluate(event, strict))
    }
}

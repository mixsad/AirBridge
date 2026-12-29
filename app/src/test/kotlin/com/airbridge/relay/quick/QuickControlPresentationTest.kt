package com.airbridge.relay.quick

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class QuickControlPresentationTest {
    private fun sender(
        listening: Boolean = true,
        running: Boolean = true,
        paused: Boolean = false
    ) = QuickSnapshot(
        isReceiver = false,
        listening = listening,
        serviceRunning = running,
        paused = paused,
        receiverEnabled = false,
        receiverTopicBlank = true,
        receiverLink = ReceiverLink.STOPPED
    )

    private fun receiver(
        listening: Boolean = true,
        running: Boolean = true,
        enabled: Boolean = true,
        topicBlank: Boolean = false,
        link: ReceiverLink = ReceiverLink.CONNECTED
    ) = QuickSnapshot(
        isReceiver = true,
        listening = listening,
        serviceRunning = running,
        paused = false,
        receiverEnabled = enabled,
        receiverTopicBlank = topicBlank,
        receiverLink = link
    )

    @Test fun senderStates() {
        val idle = QuickControlCenter.presentation(sender(listening = false, running = false))
        assertEquals("已关闭监听", idle.title)
        assertEquals("开启监听", idle.primaryLabel)
        assertEquals(QuickAction.TOGGLE_LISTENING, idle.primaryAction)
        assertEquals("打开 App", idle.secondaryLabel)
        assertEquals(QuickAction.OPEN_APP, idle.secondaryAction)

        val stopped = QuickControlCenter.presentation(sender(listening = true, running = false))
        assertEquals("服务未启动", stopped.title)
        assertEquals("启动服务", stopped.primaryLabel)
        assertEquals(QuickAction.TOGGLE_LISTENING, stopped.primaryAction)

        val paused = QuickControlCenter.presentation(sender(paused = true))
        assertEquals("已暂停", paused.title)
        assertEquals("恢复转发", paused.primaryLabel)
        assertEquals(QuickAction.TOGGLE_ACTIVE, paused.primaryAction)

        val active = QuickControlCenter.presentation(sender())
        assertEquals("正在监听", active.title)
        assertEquals("暂停转发", active.primaryLabel)
        assertEquals(QuickAction.TOGGLE_ACTIVE, active.primaryAction)
        assertEquals("关闭监听", active.secondaryLabel)
        assertEquals(QuickAction.TOGGLE_LISTENING, active.secondaryAction)
    }

    @Test fun receiverStates() {
        val off = QuickControlCenter.presentation(receiver(listening = false, running = false, enabled = false, topicBlank = true))
        assertEquals("已关闭监听", off.title)
        assertEquals("还没填主题", off.subtitle)
        assertEquals("去设置", off.primaryLabel)
        assertEquals(QuickAction.OPEN_APP, off.primaryAction)

        val offReady = QuickControlCenter.presentation(receiver(listening = false, running = false, enabled = false, topicBlank = false))
        assertEquals("已关闭监听", offReady.title)
        assertEquals("接收已关闭", offReady.subtitle)
        assertEquals("开启接收", offReady.primaryLabel)
        assertEquals(QuickAction.TOGGLE_ACTIVE, offReady.primaryAction)

        val ready = QuickControlCenter.presentation(receiver(listening = true, running = true, enabled = false, topicBlank = false))
        assertEquals("已关闭接收", ready.title)
        assertEquals("开启接收", ready.primaryLabel)
        assertEquals(QuickAction.TOGGLE_ACTIVE, ready.primaryAction)

        val blank = QuickControlCenter.presentation(receiver(topicBlank = true))
        assertEquals("还没填主题", blank.title)
        assertEquals("去设置", blank.primaryLabel)
        assertEquals(QuickAction.OPEN_APP, blank.primaryAction)

        val connected = QuickControlCenter.presentation(receiver())
        assertEquals("正在接收", connected.title)
        assertEquals("关闭接收", connected.primaryLabel)
        assertEquals(QuickIcon.RECEIVER, connected.icon)

        val failed = QuickControlCenter.presentation(receiver(link = ReceiverLink.FAILED))
        assertEquals("连接断开", failed.title)
        assertEquals(QuickAction.TOGGLE_ACTIVE, failed.primaryAction)
    }

    @Test fun tilesFollowRoleAndState() {
        val listenOff = QuickControlCenter.tileListening(sender(listening = false, running = false))
        assertEquals("AirBridge 监听", listenOff.label)
        assertFalse(listenOff.active)
        assertEquals(QuickAction.TOGGLE_LISTENING, listenOff.clickAction)

        val listenPaused = QuickControlCenter.tileListening(sender(paused = true))
        assertTrue(listenPaused.active)
        assertEquals("已暂停", listenPaused.subtitle)

        val listenReceiving = QuickControlCenter.tileListening(receiver())
        assertTrue(listenReceiving.active)
        assertEquals("正在接收", listenReceiving.subtitle)

        val activeSenderPaused = QuickControlCenter.tileActive(sender(paused = true))
        assertFalse(activeSenderPaused.active)
        assertEquals("AirBridge 转发", activeSenderPaused.label)
        assertEquals(QuickAction.TOGGLE_ACTIVE, activeSenderPaused.clickAction)

        val activeSenderOff = QuickControlCenter.tileActive(sender(listening = false, running = false))
        assertEquals(QuickAction.TOGGLE_LISTENING, activeSenderOff.clickAction)

        val activeReceiverOff = QuickControlCenter.tileActive(receiver(listening = false, running = false))
        assertEquals("AirBridge 接收", activeReceiverOff.label)
        assertEquals(QuickAction.TOGGLE_ACTIVE, activeReceiverOff.clickAction)

        val activeReceiverBlank = QuickControlCenter.tileActive(receiver(topicBlank = true))
        assertEquals(QuickAction.OPEN_APP, activeReceiverBlank.clickAction)
    }

    @Test fun widgetLayoutPicksBySize() {
        assertEquals(WidgetSize.MEDIUM, QuickControlCenter.widgetLayoutForSize(0, 0))
        assertEquals(WidgetSize.COMPACT, QuickControlCenter.widgetLayoutForSize(160, 60))
        assertEquals(WidgetSize.COMPACT, QuickControlCenter.widgetLayoutForSize(250, 48))
        assertEquals(WidgetSize.MEDIUM, QuickControlCenter.widgetLayoutForSize(250, 70))
        assertEquals(WidgetSize.MEDIUM, QuickControlCenter.widgetLayoutForSize(300, 140))
        assertEquals(WidgetSize.LARGE, QuickControlCenter.widgetLayoutForSize(300, 150))
    }

    @Test fun actionWireRoundTrip() {
        QuickAction.entries.forEach { action ->
            assertEquals(action, QuickAction.fromWire(action.wire))
        }
        assertEquals(null, QuickAction.fromWire("unknown"))
    }

    @Test fun compactButtonLabelsStayShort() {
        assertEquals("暂停", QuickControlCenter.compactLabel("暂停转发"))
        assertEquals("恢复", QuickControlCenter.compactLabel("恢复转发"))
        assertEquals("开监听", QuickControlCenter.compactLabel("开启监听"))
        assertEquals("停监听", QuickControlCenter.compactLabel("关闭监听"))
        assertEquals("开接收", QuickControlCenter.compactLabel("开启接收"))
        assertEquals("停接收", QuickControlCenter.compactLabel("关闭接收"))
        assertEquals("设置", QuickControlCenter.compactLabel("去设置"))
        assertEquals("打开", QuickControlCenter.compactLabel("打开 App"))
        // 接收端同时显示“关闭接收”和“关闭监听”时，短文案必须可区分
        assertTrue(QuickControlCenter.compactLabel("关闭接收") != QuickControlCenter.compactLabel("关闭监听"))
    }
}

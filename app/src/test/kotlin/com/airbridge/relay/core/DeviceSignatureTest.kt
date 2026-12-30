package com.airbridge.relay.core

import com.airbridge.relay.data.DeviceTagOptions
import com.airbridge.relay.ui.parseCallPresentation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DeviceSignatureTest {

    private val model = "Xiaomi 15 Ultra"
    private val system = listOf("HyperOS 2.0.7", "Android 15")

    @Test fun disabledProducesNoTag() {
        assertNull(
            DeviceSignature.tagLine(
                DeviceTagOptions(enabled = false),
                model, system, "0.15.27"
            )
        )
    }

    @Test fun modelOnlyWhenSystemHidden() {
        val tag = DeviceSignature.tagLine(
            DeviceTagOptions(enabled = true, showSystem = false, showApp = false),
            model, system, "0.15.27"
        )
        assertEquals("来自：Xiaomi 15 Ultra", tag)
    }

    @Test fun systemAddsOsAndAndroidWithoutDuplicates() {
        val options = DeviceTagOptions(enabled = true, showSystem = true, showApp = false)
        assertEquals(
            "来自：Xiaomi 15 Ultra · HyperOS 2.0.7 · Android 15",
            DeviceSignature.tagLine(
                options, model,
                listOf("HyperOS 2.0.7", "Android 15", "   ", "Android 15"), "0.15.27"
            )
        )
        assertEquals(
            "来自：Google Pixel 9 · Android 15",
            DeviceSignature.tagLine(options, "Google Pixel 9", listOf("", "Android 15"), "0.15.27")
        )
    }

    @Test fun appVersionIsOptional() {
        val tag = DeviceSignature.tagLine(
            DeviceTagOptions(enabled = true, showSystem = false, showApp = true),
            model, emptyList(), "0.15.27"
        )
        assertEquals("来自：Xiaomi 15 Ultra · AirBridge 0.15.27", tag)
    }

    @Test fun localizeAppliesToWholeLine() {
        val tag = DeviceSignature.tagLine(
            DeviceTagOptions(enabled = true, showSystem = true, showApp = false),
            model, system, "0.15.27"
        ) { line -> line.replace("来自：", "From: ") }
        assertEquals("From: Xiaomi 15 Ultra · HyperOS 2.0.7 · Android 15", tag)
    }

    @Test fun attachAppendsOnceAndKeepsBodyIntact() {
        val event = RelayEvent(EventType.SMS, "10086", "短信 · 10086", "您的验证码是 123456")
        val tag = "来自：Xiaomi 15 Ultra · Android 15"
        val tagged = DeviceSignature.attach(event, tag)
        assertEquals("您的验证码是 123456\n$tag", tagged.body)
        assertEquals(tagged, DeviceSignature.attach(tagged, tag))
        assertEquals(event, DeviceSignature.attach(event, null))
        val blank = RelayEvent(EventType.TEXT, "text", "文字消息", "   ")
        assertEquals(tag, DeviceSignature.attach(blank, tag).body)
    }

    @Test fun callDetailsStillParseWithDeviceTag() {
        val body = "13800138000\n响了 12 秒，没接到\n来电时间：2026-12-30 10:00:00\n" +
            "来自：Xiaomi 15 Ultra · HyperOS 2.0.7 · Android 15"
        val call = parseCallPresentation(body)
        assertEquals("13800138000", call?.number)
        assertNull(call?.area)
        assertEquals("2026-12-30 10:00:00", call?.time)
        assertEquals("12 秒", call?.ringDuration)

        // 英文设备签名带半角冒号，同样不能被当成归属地
        val english = "13800138000\nFrom: Xiaomi 15 Ultra · Android 15"
        assertNull(parseCallPresentation(english)?.area)
    }
}

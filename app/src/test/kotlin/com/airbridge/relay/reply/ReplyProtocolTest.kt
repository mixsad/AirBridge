package com.airbridge.relay.reply

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReplyProtocolTest {
    private val key = ReplyProtocol.deriveKey("https://ntfy.sh/", "airbridge-test", "tk_123")

    @Test fun commandRoundTrip() {
        val command = ReplyCommand("msg-1", "晚上回家吃饭", 1_800_000_000_000L, ReplyProtocol.newNonce())
        val envelope = ReplyProtocol.encryptCommand(command, key)
        assertEquals(command, ReplyProtocol.decryptCommand(envelope, key))
        assertFalse(envelope.contains("晚上回家吃饭"))
        // 相同明文每次加密的 IV 不同
        assertNotEquals(envelope, ReplyProtocol.encryptCommand(command, key))
    }

    @Test fun desktopPairingKeyEnvelopeInterop() {
        // 电脑端用配对二维码里的 32 字节密钥加密，信封格式与 Android 端一致
        val pairingKey = java.util.Base64.getDecoder().decode("MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=")
        val envelope = """{"v":1,"iv":"AAECAwQFBgcICQoL","data":"VsfWGaprs8vNlRWcS+21YZVjd+hMkRn4R/GKlpQH2OHF3xQka1O2nHi4GbtxAyahsg45fCqct7ZbYQ5/JCsvTp0yVAEGE2ubcUsmcpcSaRo+9awfKg6AyeTVNLTWION43bJmLU9QgvYCrjSvYjnSOR+4Dw=="}"""
        val expected = ReplyCommand("desktop-msg-1", "桌面端回复", 1_800_000_000_000L, "nonce-desktop-1")
        assertEquals(expected, ReplyProtocol.decryptCommand(envelope, pairingKey))
    }

    @Test fun ackRoundTripAndReasons() {
        val ack = ReplyAck("nonce-1", false, ReplyProtocol.REASON_NOT_FOUND)
        val envelope = ReplyProtocol.encryptAck(ack, key)
        assertEquals(ack, ReplyProtocol.decryptAck(envelope, key))
        val ok = ReplyAck("nonce-2", true)
        assertEquals(ok, ReplyProtocol.decryptAck(ReplyProtocol.encryptAck(ok, key), key))
        assertNull(ReplyProtocol.decryptAck(envelope, ReplyProtocol.deriveKey("https://ntfy.sh", "other", "tk_123")))
    }

    @Test fun tamperedEnvelopeFails() {
        val command = ReplyCommand("msg-1", "收到", 1_800_000_000_000L, "n1")
        val envelope = ReplyProtocol.encryptCommand(command, key)
        val tampered = envelope.replace(Regex("\"data\":\"[^\"]*\""), "\"data\":\"AAAA\"")
        assertNull(ReplyProtocol.decryptCommand(tampered, key))
        assertNull(ReplyProtocol.decryptCommand("not json", key))
        assertNull(ReplyProtocol.decryptCommand("", key))
        assertNull(ReplyProtocol.decryptCommand(envelope, ReplyProtocol.deriveKey("https://ntfy.sh", "airbridge-test", "wrong")))
    }

    @Test fun keyDependsOnServerTopicAndToken() {
        val base = ReplyProtocol.deriveKey("https://ntfy.sh", "airbridge-test", "tk_123")
        assertEquals(base.toList(), ReplyProtocol.deriveKey(" https://ntfy.sh/ ", " airbridge-test ", " tk_123 ").toList())
        assertNotEquals(base.toList(), ReplyProtocol.deriveKey("https://ntfy.sh", "airbridge-test2", "tk_123").toList())
        assertNotEquals(base.toList(), ReplyProtocol.deriveKey("https://ntfy.sh", "airbridge-test", "tk_124").toList())
        assertNotEquals(base.toList(), ReplyProtocol.deriveKey("https://ntfy.example.com", "airbridge-test", "tk_123").toList())
        assertEquals(32, base.size)
    }

    @Test fun urlsAndTopic() {
        assertEquals("airbridge-test-reply", ReplyProtocol.controlTopic(" airbridge-test "))
        assertEquals("wss://ntfy.sh/airbridge-test-reply/ws", ReplyProtocol.webSocketUrl("https://ntfy.sh/", "airbridge-test-reply"))
        assertEquals("ws://127.0.0.1:8080/t-reply/ws", ReplyProtocol.webSocketUrl("http://127.0.0.1:8080", "t-reply"))
        assertEquals("wss://ntfy.sh/t-reply/ws", ReplyProtocol.webSocketUrl("", "t-reply"))
        assertEquals("https://ntfy.sh/t-reply", ReplyProtocol.publishUrl("", "t-reply"))
        assertEquals("https://ntfy.sh/t-reply/json?poll=1&since=123", ReplyProtocol.pollUrl("https://ntfy.sh", "t-reply", 123))
    }

    @Test fun commandValidation() {
        val now = 1_800_000_000_000L
        val valid = ReplyCommand("msg-1", "hi", now, "nonce")
        assertTrue(ReplyProtocol.validCommand(valid, now))
        assertTrue(ReplyProtocol.validCommand(valid, now + ReplyProtocol.COMMAND_TTL_MILLIS))
        assertFalse(ReplyProtocol.validCommand(valid, now + ReplyProtocol.COMMAND_TTL_MILLIS + 1))
        assertFalse(ReplyProtocol.validCommand(valid, now - ReplyProtocol.COMMAND_TTL_MILLIS - 1))
        assertFalse(ReplyProtocol.validCommand(valid.copy(messageId = " "), now))
        assertFalse(ReplyProtocol.validCommand(valid.copy(nonce = ""), now))
        assertFalse(ReplyProtocol.validCommand(valid.copy(text = "   "), now))
        assertFalse(ReplyProtocol.validCommand(valid.copy(text = "a".repeat(ReplyProtocol.MAX_TEXT_LENGTH + 1)), now))
        assertTrue(ReplyProtocol.validCommand(valid.copy(text = "a".repeat(ReplyProtocol.MAX_TEXT_LENGTH)), now))
    }

    @Test fun messageIdFromPublishResponse() {
        assertEquals("abc123", ReplyProtocol.messageId("""{"id":"abc123","time":1700000000,"event":"message"}"""))
        assertNull(ReplyProtocol.messageId("""{"id":""}"""))
        assertNull(ReplyProtocol.messageId("""{"event":"message"}"""))
        assertNull(ReplyProtocol.messageId("not json"))
        assertNull(ReplyProtocol.messageId(""))
    }
}

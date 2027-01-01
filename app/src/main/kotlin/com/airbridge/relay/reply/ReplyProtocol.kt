package com.airbridge.relay.reply

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive
import okio.ByteString.Companion.decodeBase64
import okio.ByteString.Companion.toByteString
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * AirBridge 接收端 → 发送端的远程回复协议。
 *
 * 与普通转发共用同一个 ntfy 服务器、主题和 token，但指令走单独的 `<topic>-reply` 主题：
 * - 发送端开启「远程回复」后，转发短信 / 应用通知时附带 `airbridge_reply` 标签；
 * - 接收端在可回复的消息详情里输入文字，用主题派生的 AES-256-GCM 密钥加密指令后发到控制主题；
 * - 发送端常驻监听控制主题，解密后通过原通知的快捷回复（RemoteInput）提交，并回传一条加密回执。
 *
 * 这里只放纯协议逻辑，方便在 JVM 单元测试里验证加解密和字段校验。
 */
@Serializable
internal data class ReplyCommand(
    val messageId: String,
    val text: String,
    val ts: Long,
    val nonce: String
)

@Serializable
internal data class ReplyAck(
    val forNonce: String,
    val ok: Boolean,
    val reason: String? = null
)

@Serializable
internal data class ReplyEnvelope(
    val v: Int = 1,
    val iv: String,
    val data: String
)

internal object ReplyProtocol {
    const val TAG_REPLYABLE = "airbridge_reply"
    const val TAG_COMMAND = "airbridge_reply_cmd"
    const val TAG_ACK = "airbridge_reply_ack"

    const val MAX_TEXT_LENGTH = 500
    const val COMMAND_TTL_MILLIS = 10 * 60 * 1000L
    const val TARGET_TTL_MILLIS = 24 * 60 * 60 * 1000L
    const val NONCE_TTL_MILLIS = 60 * 60 * 1000L

    const val REASON_EXPIRED = "expired"
    const val REASON_NOT_FOUND = "notification_gone"
    const val REASON_REDACTED = "redacted"
    const val REASON_UNSUPPORTED = "unsupported"
    const val REASON_LISTENER_OFF = "listener_off"
    const val REASON_FAILED = "failed"

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }
    private val random = SecureRandom()

    /** 控制主题固定为「原主题-reply」，发送端和接收端各自从已有配置推导，不需要额外配对。 */
    fun controlTopic(topic: String): String = "${topic.trim()}-reply"

    fun normalizeServer(server: String): String =
        server.trim().ifBlank { "https://ntfy.sh" }.trimEnd('/')

    fun webSocketUrl(server: String, topic: String): String {
        val clean = normalizeServer(server)
        val lower = clean.lowercase()
        val base = when {
            lower.startsWith("https://") -> "wss://${clean.substring(8)}"
            lower.startsWith("http://") -> "ws://${clean.substring(7)}"
            lower.startsWith("wss://") -> "wss://${clean.substring(6)}"
            lower.startsWith("ws://") -> "ws://${clean.substring(5)}"
            else -> "wss://$clean"
        }
        return "$base/$topic/ws"
    }

    fun publishUrl(server: String, topic: String): String =
        "${normalizeServer(server)}/$topic"

    fun pollUrl(server: String, topic: String, sinceSeconds: Long): String =
        "${publishUrl(server, topic)}/json?poll=1&since=$sinceSeconds"

    /** 两端都从同一组 ntfy 配置派生，服务器地址、主题或 token 不同就无法互相解密。 */
    fun deriveKey(server: String, topic: String, token: String): ByteArray {
        val seed = "airbridge-reply-v1\n${normalizeServer(server)}\n${topic.trim()}\n${token.trim()}"
        return MessageDigest.getInstance("SHA-256").digest(seed.toByteArray(Charsets.UTF_8))
    }

    fun newNonce(): String {
        val bytes = ByteArray(12)
        random.nextBytes(bytes)
        return bytes.toByteString().base64()
    }

    fun messageId(publishResponseBody: String): String? {
        return runCatching {
            val obj = json.parseToJsonElement(publishResponseBody) as? JsonObject ?: return@runCatching null
            obj["id"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() }
        }.getOrNull()
    }

    fun encryptCommand(command: ReplyCommand, key: ByteArray): String =
        encrypt(json.encodeToString(command), key)

    fun decryptCommand(envelope: String, key: ByteArray): ReplyCommand? {
        val raw = decrypt(envelope, key) ?: return null
        return runCatching { json.decodeFromString<ReplyCommand>(raw) }.getOrNull()
    }

    fun encryptAck(ack: ReplyAck, key: ByteArray): String =
        encrypt(json.encodeToString(ack), key)

    fun decryptAck(envelope: String, key: ByteArray): ReplyAck? {
        val raw = decrypt(envelope, key) ?: return null
        return runCatching { json.decodeFromString<ReplyAck>(raw) }.getOrNull()
    }

    fun validCommand(command: ReplyCommand, now: Long = System.currentTimeMillis()): Boolean {
        if (command.messageId.isBlank() || command.nonce.isBlank()) return false
        if (command.text.isBlank() || command.text.length > MAX_TEXT_LENGTH) return false
        return kotlin.math.abs(now - command.ts) <= COMMAND_TTL_MILLIS
    }

    private fun encrypt(plain: String, key: ByteArray): String {
        val iv = ByteArray(12).also { random.nextBytes(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(
            Cipher.ENCRYPT_MODE,
            SecretKeySpec(key, "AES"),
            GCMParameterSpec(128, iv)
        )
        val encrypted = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        return json.encodeToString(
            ReplyEnvelope(
                v = 1,
                iv = iv.toByteString().base64(),
                data = encrypted.toByteString().base64()
            )
        )
    }

    private fun decrypt(envelope: String, key: ByteArray): String? {
        return runCatching {
            val env = json.decodeFromString<ReplyEnvelope>(envelope)
            if (env.v != 1) return@runCatching null
            val iv = env.iv.decodeBase64() ?: return@runCatching null
            val data = env.data.decodeBase64() ?: return@runCatching null
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(
                Cipher.DECRYPT_MODE,
                SecretKeySpec(key, "AES"),
                GCMParameterSpec(128, iv.toByteArray())
            )
            String(cipher.doFinal(data.toByteArray()), Charsets.UTF_8)
        }.getOrNull()
    }
}

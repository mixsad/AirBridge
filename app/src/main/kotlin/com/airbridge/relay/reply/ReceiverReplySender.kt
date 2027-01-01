package com.airbridge.relay.reply

import android.content.Context
import com.airbridge.relay.core.AppGraph
import com.airbridge.relay.send.Http
import kotlinx.coroutines.delay
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * 接收端发送回复指令：把文字加密后发到控制主题，并轮询发送端的加密回执。
 *
 * 只在用户点「发送回复」时短暂联网，不额外维持长连接，不影响接收端原有的 ntfy 订阅。
 */
internal object ReceiverReplySender {

    class Attempt(
        val nonce: String,
        val server: String,
        val controlTopic: String,
        val token: String,
        val key: ByteArray,
        val sinceSeconds: Long
    )

    data class Ack(val ok: Boolean, val reason: String? = null)

    @Serializable
    private data class ControlLine(
        val event: String = "",
        val message: String = "",
        val tags: List<String> = emptyList()
    )

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    suspend fun publish(context: Context, replyId: String, text: String): Result<Attempt> {
        val body = text.trim().take(ReplyProtocol.MAX_TEXT_LENGTH)
        if (replyId.isBlank() || body.isBlank()) return Result.failure(IllegalArgumentException("empty"))
        val config = AppGraph.settings.receiver.normalized()
        if (config.topic.isBlank()) return Result.failure(IllegalStateException("unconfigured"))
        val server = ReplyProtocol.normalizeServer(config.server)
        val key = ReplyProtocol.deriveKey(server, config.topic, config.token)
        val control = ReplyProtocol.controlTopic(config.topic)
        val now = System.currentTimeMillis()
        val nonce = ReplyProtocol.newNonce()
        val envelope = ReplyProtocol.encryptCommand(
            ReplyCommand(messageId = replyId, text = body, ts = now, nonce = nonce),
            key
        )
        val headers = buildMap {
            put("Tags", ReplyProtocol.TAG_COMMAND)
            if (config.token.isNotBlank()) put("Authorization", "Bearer ${config.token}")
        }
        val result = Http.postText(
            ReplyProtocol.publishUrl(server, control),
            envelope,
            headers
        )
        if (!result.ok) return Result.failure(IllegalStateException(result.describe()))
        return Result.success(
            Attempt(
                nonce = nonce,
                server = server,
                controlTopic = control,
                token = config.token,
                key = key,
                sinceSeconds = now / 1000 - 1
            )
        )
    }

    suspend fun awaitAck(attempt: Attempt, timeoutMillis: Long = 10_000L): Ack? {
        val deadline = System.currentTimeMillis() + timeoutMillis
        val headers = if (attempt.token.isNotBlank()) {
            mapOf("Authorization" to "Bearer ${attempt.token}")
        } else emptyMap()
        while (System.currentTimeMillis() < deadline) {
            val result = Http.getJson(
                ReplyProtocol.pollUrl(attempt.server, attempt.controlTopic, attempt.sinceSeconds),
                headers
            )
            if (result.ok) {
                val ack = parseAck(result.body, attempt)
                if (ack != null) return ack
            }
            delay(500L)
        }
        return null
    }

    private fun parseAck(body: String, attempt: Attempt): Ack? {
        val trimmed = body.trim()
        if (trimmed.isEmpty()) return null
        val lines = if (trimmed.startsWith("[")) {
            runCatching { json.decodeFromString<List<ControlLine>>(trimmed) }.getOrDefault(emptyList())
        } else {
            trimmed.lineSequence().mapNotNull { line ->
                runCatching { json.decodeFromString<ControlLine>(line) }.getOrNull()
            }.toList()
        }
        for (line in lines) {
            if (line.event.isNotBlank() && line.event != "message") continue
            if (line.tags.none { it.equals(ReplyProtocol.TAG_ACK, ignoreCase = true) }) continue
            val ack = ReplyProtocol.decryptAck(line.message.trim(), attempt.key) ?: continue
            if (ack.forNonce != attempt.nonce) continue
            return Ack(ack.ok, ack.reason)
        }
        return null
    }
}

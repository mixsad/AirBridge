package com.airbridge.relay.send

import com.airbridge.relay.core.RelayEvent
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.io.ByteArrayOutputStream
import java.text.SimpleDateFormat
import java.util.Base64
import java.util.Date
import java.util.Locale
import java.util.zip.Deflater

/**
 * 长通知在 iPhone 通知栏里显示不下时，点通知跳到官网的静态详情页看完整内容。
 *
 * 正文被压缩后放在 URL 的 `#z=` 片段里，由浏览器本地解码，不会上传到服务器。
 */
object NotificationViewer {

    const val BASE_URL = "https://37pgbq8yp7qr4h7a8xa.traesite.cn/view.html"

    /** 正文超过这个字数就认为通知栏显示不下，改用详情页承载全文。 */
    const val LONG_BODY_THRESHOLD = 80

    /** 通知里保留的预览字数（超出后补「点按查看全文」）。 */
    private const val PREVIEW_CHARS = 55

    fun isLongBody(body: String): Boolean = codePointLength(body) > LONG_BODY_THRESHOLD

    /** 通知栏里显示的短预览，避免把整段正文再塞进推送造成 payload 超限。 */
    fun preview(body: String): String {
        if (codePointLength(body) <= PREVIEW_CHARS) return body
        return body.takeCodePoints(PREVIEW_CHARS).trimEnd() + "… 点按查看全文"
    }

    /** 生成静态详情页地址；正文压缩后放进 URL 片段。 */
    fun buildUrl(event: RelayEvent): String? {
        val time = SimpleDateFormat("MM-dd HH:mm", Locale.CHINA).format(
            Date(if (event.timestamp > 0) event.timestamp else System.currentTimeMillis())
        )
        val json = buildJsonObject {
            put("k", event.type.wire)
            put("t", event.title)
            put("b", event.body)
            event.code?.takeIf { it.isNotBlank() }?.let { put("c", it) }
            put("i", time)
        }.toString()
        val compressed = runCatching { deflateRaw(json.toByteArray(Charsets.UTF_8)) }.getOrNull() ?: return null
        val encoded = Base64.getUrlEncoder().withoutPadding().encodeToString(compressed)
        return "$BASE_URL#z=$encoded"
    }

    private fun deflateRaw(input: ByteArray): ByteArray {
        val deflater = Deflater(Deflater.BEST_COMPRESSION, true)
        try {
            deflater.setInput(input)
            deflater.finish()
            val out = ByteArrayOutputStream()
            val buffer = ByteArray(1024)
            while (!deflater.finished()) {
                val count = deflater.deflate(buffer)
                out.write(buffer, 0, count)
            }
            return out.toByteArray()
        } finally {
            deflater.end()
        }
    }

    private fun codePointLength(text: String): Int = text.codePointCount(0, text.length)

    private fun String.takeCodePoints(count: Int): String {
        if (count <= 0) return ""
        val total = codePointCount(0, length)
        if (total <= count) return this
        return substring(0, offsetByCodePoints(0, count))
    }
}

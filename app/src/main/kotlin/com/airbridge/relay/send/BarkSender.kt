package com.airbridge.relay.send

import android.content.Context
import com.airbridge.relay.core.EventType
import com.airbridge.relay.core.RelayEvent
import com.airbridge.relay.data.ChannelConfig
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/** Bark：iPhone 上的推送 App，验证码会自动复制到剪贴板。 */
class BarkSender : Sender {

    override val id = "bark"
    override val displayName = "Bark"
    override val description = "iPhone 推送，验证码自动进剪贴板"

    override fun params() = listOf(
        ParamSpec("device_key", "Device Key", "Bark App 首页显示的密钥", secret = true),
        ParamSpec("server", "服务器地址", "默认 https://api.day.app，可填自建地址", required = false)
    )

    override fun guide() = listOf(
        GuideStep("在 iPhone 上打开 App Store，搜索「Bark」并安装（免费）。"),
        GuideStep("打开 Bark，首页那串字符就是 Device Key，点一下复制。"),
        GuideStep("粘贴到下面的 Device Key，点「保存并测试」，iPhone 应该立刻收到。"),
        GuideStep(
            "想自己搭推送服务器的话，把 bark-server 的 https 地址填到「服务器地址」。",
            "Bark 的 GitHub",
            "https://github.com/Finb/Bark"
        )
    )

    override fun tip() = "验证码会自动复制到剪贴板，不用额外设置。" +
        "粘贴整条推送地址也可以，App 会自动取出中间的 Key。"

    override fun normalize(paramKey: String, value: String): String = when (paramKey) {
        "device_key" -> extractKey(value)
        "server" -> normalizeServer(value)
        else -> value.trim()
    }

    override suspend fun send(context: Context, event: RelayEvent, config: ChannelConfig): SendResult {
        val key = extractKey(config.params["device_key"].orEmpty())
        if (key.isBlank()) return SendResult.Err("Device Key 不能为空")
        val base = normalizeServer(config.params["server"].orEmpty())
        val title = safeTitle(event.title)
        val body = withImageMarker(safeBody(event.body), event.liveImage() != null)
        val urgent = event.code != null || event.type == EventType.CALL || event.type == EventType.MISSED_CALL

        fun buildPayload(bodyText: String, viewerUrl: String?): String = buildJsonObject {
            put("device_key", key)
            put("title", title)
            put("body", bodyText)
            put("group", "airbridge-${event.type.wire}")
            put("level", if (urgent) "timeSensitive" else "active")
            put("isArchive", "1")
            event.code?.let {
                put("automaticallyCopy", "1")
                put("copy", it)
            }
            viewerUrl?.let { put("url", it) }
        }.toString()

        // 长内容：通知里只放短预览，完整正文放进官网静态详情页的 URL 片段，点通知即可查看
        val viewerUrl = if (NotificationViewer.isLongBody(body)) {
            NotificationViewer.buildUrl(event.copy(title = title, body = body))
        } else {
            null
        }
        val viewerPayload = viewerUrl?.let {
            buildPayload(NotificationViewer.preview(body), it)
        }
        val payload = if (viewerPayload != null && viewerPayload.toByteArray(Charsets.UTF_8).size <= MAX_VIEWER_PAYLOAD_BYTES) {
            viewerPayload
        } else {
            // 极长内容压缩后仍超出 APNs 预算时退回原样发送，保持旧行为
            buildPayload(body, null)
        }

        val result = Http.postJson("$base/push", payload)
        if (!result.ok) return SendResult.Err(result.describe())
        val code = Sign.jsonInt(result.body, "code")
        return if (code == null || code == 200) SendResult.Ok
        else SendResult.Err("Bark 返回 ${result.body.take(120)}")
    }

    companion object {
        const val DEFAULT_SERVER = "https://api.day.app"

        /** 给 Bark / APNs 的其余字段留出余量，避免总 payload 超过 APNs 的 4KB 上限。 */
        private const val MAX_VIEWER_PAYLOAD_BYTES = 3200

        /**
         * 用户很可能粘贴整条推送地址（https://api.day.app/KEY/标题/内容?参数），
         * 这里只取域名后的第一段，也就是 Device Key。
         * 只在第一段确实像域名（含点）时才处理，避免用户逐字输入到一半被拆掉。
         */
        fun extractKey(raw: String): String {
            val value = raw.trim().trim('"', '\'', '“', '”').replace(Regex("\\s+"), "")
            if (value.isEmpty() || !value.contains('/')) return value
            val withoutScheme = value
                .removePrefix("https://").removePrefix("http://")
                .removePrefix("HTTPS://").removePrefix("HTTP://")
            val segments = withoutScheme.split('/').filter { it.isNotBlank() }
            if (segments.size < 2 || !segments[0].contains('.')) return value
            return segments[1].substringBefore('?').substringBefore('#')
        }

        /**
         * 服务器地址只保留服务根地址，避免误贴整条推送 URL 后拼出
         * `/KEY/title/body/push` 这类路径，被 Bark 的路径兼容规则把 title/body 当成通知内容。
         */
        fun normalizeServer(raw: String): String {
            val input = raw.trim().trim('"', '\'', '“', '”').trim()
            if (input.isEmpty()) return DEFAULT_SERVER
            val withScheme = if (input.startsWith("https://", ignoreCase = true) ||
                input.startsWith("http://", ignoreCase = true)
            ) {
                input
            } else {
                "https://$input"
            }
            val url = withScheme.toHttpUrlOrNull() ?: return input
            val segments = url.pathSegments.filter { it.isNotBlank() }
            val officialHost = url.host.equals("api.day.app", ignoreCase = true)
            val looksLikeKey = segments.size == 1 && segments[0].length >= 12
            val hasPlaceholder = segments.any {
                it.equals("title", ignoreCase = true) ||
                    it.equals("body", ignoreCase = true) ||
                    it.equals("subtitle", ignoreCase = true) ||
                    it.equals("push", ignoreCase = true)
            }
            // 自建服务可能挂在短子路径下（如 /bark）时保留；官方域名、疑似 Key、完整推送链接一律归到根地址
            val keepSubpath = !officialHost && segments.size == 1 && !looksLikeKey && !hasPlaceholder
            val builder = url.newBuilder().query(null).fragment(null)
            builder.encodedPath(if (keepSubpath) url.encodedPath.trimEnd('/') else "/")
            return builder.build().toString().trimEnd('/')
        }

        /** 历史遗留或异常事件里可能残留占位文字，发送前再兜一层，避免把字面量 title / body 发到手机。 */
        private fun safeTitle(raw: String): String {
            val text = raw.trim()
            return if (text.isEmpty() || text.equals("title", ignoreCase = true) || text.equals("body", ignoreCase = true)) {
                "AirBridge"
            } else {
                text
            }
        }

        private fun safeBody(raw: String): String {
            val text = raw.trim()
            return if (text.isEmpty() || text.equals("title", ignoreCase = true) || text.equals("body", ignoreCase = true)) {
                "收到一条通知，请在手机上查看"
            } else {
                text
            }
        }
    }
}

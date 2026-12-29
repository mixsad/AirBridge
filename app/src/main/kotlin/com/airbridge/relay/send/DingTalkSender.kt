package com.airbridge.relay.send

import android.content.Context
import com.airbridge.relay.core.RelayEvent
import com.airbridge.relay.data.ChannelConfig
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** 钉钉自定义机器人（支持加签）。 */
class DingTalkSender : Sender {

    override val id = "dingtalk"
    override val displayName = "钉钉机器人"
    override val description = "钉钉群自定义机器人 Webhook"

    override fun params() = listOf(
        ParamSpec("webhook", "Webhook 地址", "https://oapi.dingtalk.com/robot/send?access_token=...（只粘贴 access_token 值也会自动补全）"),
        ParamSpec("secret", "加签密钥", "机器人安全设置里的加签密钥，可留空", required = false, secret = true)
    )

    override fun guide() = listOf(
        GuideStep("在钉钉里建一个只有你自己的群。"),
        GuideStep(
            "群设置 → 智能群助手 → 添加机器人 → 自定义（通过 Webhook 接入）。",
            "官方图文教程",
            "https://open.dingtalk.com/document/dingstart/custom-bot-creation-and-installation"
        ),
        GuideStep(
            "安全设置勾选「加签」，复制密钥填到「加签密钥」。",
            "加签说明",
            "https://open.dingtalk.com/document/dingstart/customize-robot-security-settings"
        ),
        GuideStep("复制 Webhook 地址（或只复制 access_token）粘贴到下面，App 会自动补全完整地址。")
    )

    override fun tip() = "地址和加签密钥要配套，缺一个或对不上会报 sign not match；Webhook 只粘贴 access_token 也能识别。"

    override fun normalize(paramKey: String, value: String): String = when (paramKey) {
        "webhook" -> normalizeWebhook(value)
        else -> value.trim()
    }

    override suspend fun send(context: Context, event: RelayEvent, config: ChannelConfig): SendResult {
        val webhook = normalizeWebhook(config.params["webhook"].orEmpty())
        val scheme = webhook.lowercase()
        if (!scheme.startsWith("https://") && !scheme.startsWith("http://")) {
            return SendResult.Err("Webhook 地址不正确：请粘贴钉钉机器人的完整 Webhook 地址，或只粘贴 access_token")
        }
        val secret = config.params["secret"].orEmpty().trim()

        val url = if (secret.isBlank()) webhook else {
            val timestamp = System.currentTimeMillis()
            val sign = Sign.hmacSha256Base64(secret, "$timestamp\n$secret")
            val joiner = if (webhook.contains("?")) "&" else "?"
            "$webhook${joiner}timestamp=$timestamp&sign=${Sign.urlEncode(sign)}"
        }

        val payload = buildJsonObject {
            put("msgtype", "text")
            put("text", buildJsonObject { put("content", "${event.title}\n${withImageMarker(event.body, event.liveImage() != null)}") })
        }

        val result = Http.postJson(url, payload.toString())
        if (!result.ok) return SendResult.Err(result.describe())
        val code = Sign.jsonInt(result.body, "errcode")
        return if (code == null || code == 0) SendResult.Ok
        else SendResult.Err("钉钉返回 ${result.body.take(120)}")
    }

    companion object {
        private const val DEFAULT_WEBHOOK = "https://oapi.dingtalk.com/robot/send"
        private val URL_IN_TEXT = Regex("https?://[^\\s\"'<>，。；;、）)】]+", RegexOption.IGNORE_CASE)
        private val ACCESS_TOKEN = Regex("(?:^|[?&])access_token=([A-Za-z0-9_%.+-]+)", RegexOption.IGNORE_CASE)
        private val PURE_TOKEN = Regex("^[A-Za-z0-9_-]{16,256}$")

        /**
         * 把用户粘贴的内容整理成完整的钉钉 Webhook 地址，兼容：
         * - 完整地址 `https://oapi.dingtalk.com/robot/send?access_token=...`（含前后说明文字）；
         * - 缺少协议的 `oapi.dingtalk.com/robot/send?access_token=...`；
         * - 只复制了 `access_token=...` / `?access_token=...`；
         * - 只复制了 access_token 值本身（钉钉机器人页里那一串字符）。
         */
        fun normalizeWebhook(raw: String): String {
            val cleaned = raw
                .replace('\u00A0', ' ')
                .replace("\u200B", "")
                .replace("\uFEFF", "")
                .trim()
                .trim('"', '\'', '`', '“', '”', '‘', '’', '「', '」', '《', '》')
                .trim()
            if (cleaned.isEmpty()) return ""

            URL_IN_TEXT.find(cleaned)?.value?.let { found ->
                val url = trimUrlTail(found)
                val token = tokenOf(url)
                if (token != null && url.contains("dingtalk.com", ignoreCase = true)) {
                    return "$DEFAULT_WEBHOOK?access_token=$token"
                }
                return url
            }

            val hosts = listOf("oapi.dingtalk.com", "api.dingtalk.com")
            val hostIndex = hosts.mapNotNull { host ->
                cleaned.indexOf(host, ignoreCase = true).takeIf { it >= 0 }
            }.minOrNull()
            if (hostIndex != null) {
                val url = trimUrlTail("https://" + cleaned.substring(hostIndex).substringBefore('\n').substringBefore(' '))
                val token = tokenOf(url)
                if (token != null) return "$DEFAULT_WEBHOOK?access_token=$token"
                return url
            }

            tokenOf(cleaned)?.let { return "$DEFAULT_WEBHOOK?access_token=$it" }
            if (PURE_TOKEN.matches(cleaned)) return "$DEFAULT_WEBHOOK?access_token=$cleaned"
            return cleaned
        }

        private fun tokenOf(text: String): String? =
            ACCESS_TOKEN.find(text)?.groupValues?.getOrNull(1)?.trim('"', '\'', ' ', '\n')

        private fun trimUrlTail(value: String): String =
            value.trimEnd(')', '）', ']', '】', '}', '>', '.', ',', '，', '。', '；', ';', '"', '\'', '`', ' ')
    }
}

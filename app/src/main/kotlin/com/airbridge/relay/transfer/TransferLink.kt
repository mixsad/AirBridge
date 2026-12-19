package com.airbridge.relay.transfer

import java.net.URI
import java.net.URLDecoder

/**
 * 扫码 / 深链得到的局域网传输地址。
 *
 * 二维码里放的是普通 HTTP 地址（带 `#c=配对码`）：iPhone 相机扫码会直接打开浏览器；
 * AirBridge 内置扫码器识别后直接进入 App 内的接收页面。
 */
data class TransferLink(
    val host: String,
    val port: Int,
    val code: String
) {
    val baseUrl: String get() = "http://$host:$port"

    /** 展示在 App 里的二维码内容；配对码放在片段里，不会发到服务器日志。 */
    fun qrContent(): String = "$baseUrl/#c=$code"

    companion object {
        private val HOST = Regex("[0-9A-Za-z.\\-]+")
        private val CODE = Regex("\\d{6}")

        fun parse(raw: String): TransferLink? {
            val text = raw.trim()
            if (text.isEmpty()) return null
            return if (text.startsWith("airbridge://", ignoreCase = true)) {
                parseDeepLink(text)
            } else {
                parseHttpUrl(text)
            }
        }

        private fun parseDeepLink(text: String): TransferLink? {
            val uri = runCatching { URI(text) }.getOrNull() ?: return null
            if (!uri.host.equals("transfer", ignoreCase = true)) return null
            val params = parseParams(uri.rawQuery)
            val host = params["host"]?.trim().orEmpty()
            val port = params["port"]?.toIntOrNull() ?: return null
            val code = params["code"]?.trim().orEmpty()
            return build(host, port, code)
        }

        private fun parseHttpUrl(text: String): TransferLink? {
            val uri = runCatching { URI(text) }.getOrNull() ?: return null
            if (!uri.scheme.equals("http", ignoreCase = true)) return null
            val host = uri.host?.trim().orEmpty()
            val port = if (uri.port > 0) uri.port else 80
            val code = parseParams(uri.fragment)["c"]
                ?: parseParams(uri.rawQuery)["c"]
                ?: return null
            return build(host, port, code.trim())
        }

        private fun build(host: String, port: Int, code: String): TransferLink? {
            if (host.isEmpty() || !HOST.matches(host)) return null
            if (port !in 1..65535) return null
            val digits = code.filter { it.isDigit() }
            if (!CODE.matches(digits)) return null
            return TransferLink(host, port, digits)
        }

        private fun parseParams(raw: String?): Map<String, String> {
            if (raw.isNullOrBlank()) return emptyMap()
            val result = LinkedHashMap<String, String>()
            raw.split('&').forEach { part ->
                if (part.isBlank()) return@forEach
                val index = part.indexOf('=')
                val key = runCatching {
                    URLDecoder.decode(if (index >= 0) part.substring(0, index) else part, "UTF-8")
                }.getOrDefault("")
                val value = runCatching {
                    URLDecoder.decode(if (index >= 0) part.substring(index + 1) else "", "UTF-8")
                }.getOrDefault("")
                if (key.isNotBlank()) result[key] = value
            }
            return result
        }
    }
}

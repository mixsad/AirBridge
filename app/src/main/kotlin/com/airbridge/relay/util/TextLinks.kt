package com.airbridge.relay.util

/** 正文里识别出的一段链接；[display] 是原文片段，[url] 是实际打开的地址。 */
data class TextLink(
    val start: Int,
    val end: Int,
    val display: String,
    val url: String
)

/**
 * 从短信 / 通知正文里找出可点击的链接。
 *
 * 只识别 http(s)、www. 开头，以及「域名 + 路径」这种裸链接（如 t.cn/abc）；
 * 不做泛化的「任意 xxx.xxx」匹配，避免把版本号、金额识别成链接。
 */
object TextLinks {

    private const val URL_CHARS = "A-Za-z0-9\\-._~:/?#\\[\\]@!$&'()*+,;=%"

    private val PATTERN = Regex(
        "(?i)(?<![A-Za-z0-9@])(" +
            "https?://[$URL_CHARS]+" +
            "|www\\.[$URL_CHARS]+" +
            "|(?:[A-Za-z0-9](?:[A-Za-z0-9-]*[A-Za-z0-9])?\\.)+[A-Za-z]{2,}/[$URL_CHARS]+" +
            ")"
    )

    private const val TRAILING = ".,;:!?)]}'\""

    fun find(text: String): List<TextLink> {
        if (text.isBlank()) return emptyList()
        val links = ArrayList<TextLink>()
        for (match in PATTERN.findAll(text)) {
            var display = match.value
            var end = match.range.last + 1
            while (display.isNotEmpty() && display.last() in TRAILING) {
                display = display.dropLast(1)
                end--
            }
            if (display.isEmpty()) continue
            val lower = display.lowercase()
            val url = if (lower.startsWith("http://") || lower.startsWith("https://")) {
                display
            } else {
                "https://$display"
            }
            if (end > match.range.first) {
                links.add(TextLink(match.range.first, end, display, url))
            }
        }
        return links
    }
}

package com.airbridge.relay.core

/** 从短信 / 通知文本中提取验证码。只有出现关键词时才提取，避免把金额、卡号尾号当成验证码。 */
object VerificationCode {
    private val KEYWORDS = listOf(
        "验证码", "校验码", "动态码", "确认码", "安全码", "口令",
        "verification code", "verify code", "security code", "otp", "code"
    )
    private val DIGITS = Regex("(?<!\\d)(\\d{4,8})(?!\\d)")

    fun extract(text: String): String? {
        if (text.isBlank()) return null
        val lower = text.lowercase()
        val hit = KEYWORDS.mapNotNull { keyword -> lower.indexOf(keyword).takeIf { it >= 0 } }.minOrNull()
            ?: return null
        val start = (hit - 16).coerceAtLeast(0)
        val end = (hit + 48).coerceAtMost(text.length)
        return DIGITS.find(text.substring(start, end))?.groupValues?.get(1)
    }
}

package com.airbridge.relay.ui

import com.airbridge.relay.core.EventType
import com.airbridge.relay.i18n.AppLanguage

/** 从通知正文里解析出的来电详情，详情页、消息列表和日志列表共用。 */
data class CallPresentation(
    val number: String,
    val area: String? = null,
    val time: String? = null,
    val ringDuration: String? = null,
    val contact: String? = null,
    val viaNumber: String? = null,
    val forwarded: Boolean = false
) {
    val displayNumber: String get() = formatDisplayNumber(number)

    val headline: String get() = contact?.takeIf { it.isNotBlank() } ?: displayNumber

    val hasDetails: Boolean
        get() = area != null || time != null || ringDuration != null || contact != null ||
            viaNumber != null || forwarded

    /** 给详情页用的一句自然描述，不再是一串干巴巴的字段。 */
    fun summary(type: EventType): String {
        val region = area
            ?.takeUnless { it == "未知归属地" }
            ?.substringBefore(" · ")
            ?.substringBefore(" ")
            ?.trim()
            ?.takeIf { it.isNotEmpty() }

        return when (type) {
            EventType.MISSED_CALL -> buildString {
                append(
                    AppLanguage.translate(
                        if (region != null) "来自${region}的来电" else "这个号码打来电话"
                    )
                )
                if (ringDuration != null) {
                    append(
                        AppLanguage.translate(
                            "，响了 ${AppLanguage.translate(ringDuration)}，没接到。"
                        )
                    )
                } else {
                    append(AppLanguage.translate("，响铃后没接到。"))
                }
            }

            EventType.CALL -> buildString {
                append(
                    AppLanguage.translate(
                        if (region != null) "来自${region}的来电" else "有来电"
                    )
                )
                append(AppLanguage.translate("，已及时提醒。"))
            }

            else -> ""
        }
    }

    /** 列表里的第二行：联系人时补号码，再拼归属地和响铃时长；没有详情时退回一句简短说明。 */
    fun listMeta(type: EventType): String {
        val parts = ArrayList<String>(3)
        if (!contact.isNullOrBlank()) parts += displayNumber
        area?.let { parts += it }
        if (type == EventType.MISSED_CALL && ringDuration != null) {
            parts += AppLanguage.translate("响铃 ${AppLanguage.translate(ringDuration)}")
        }
        if (parts.isNotEmpty()) return parts.joinToString(" · ")
        return when (type) {
            EventType.MISSED_CALL -> AppLanguage.translate("响铃后没接到")
            EventType.CALL -> AppLanguage.translate("来电已提醒")
            else -> ""
        }
    }
}

/** 解析来电正文，兼容新版自然文案和旧版「字段：值」格式。 */
fun parseCallPresentation(body: String): CallPresentation? {
    val lines = body.lines().map { it.trim() }.filter { it.isNotEmpty() }
    if (lines.isEmpty()) return null
    val number = lines.first()
    if (number.contains("：") || number.contains(":")) return null

    var area: String? = null
    var time: String? = null
    var ringDuration: String? = null
    var contact: String? = null
    var viaNumber: String? = null
    var forwarded = false

    for (line in lines.drop(1)) {
        val colon = line.indexOfFirst { it == '：' || it == ':' }
        if (colon > 0) {
            val key = line.substring(0, colon).trim()
            val value = line.substring(colon + 1).trim()
            if (value.isEmpty()) continue
            when (key) {
                "归属地" -> area = if (value == "未知") "未知归属地" else value
                "来电时间" -> time = value
                "响铃时长", "通话时长" -> ringDuration = value
                "联系人" -> contact = value
                "被呼号码" -> viaNumber = value
                "呼叫转移" -> forwarded = value == "是"
            }
            continue
        }
        val duration = Regex("响了?\\s*(\\d+)\\s*秒").find(line)
        if (duration != null) {
            if (ringDuration == null) ringDuration = "${duration.groupValues[1]} 秒"
        } else if (area == null && !line.contains("没接") && !line.contains("来电")) {
            area = line
        }
    }

    return CallPresentation(
        number = number,
        area = area,
        time = time,
        ringDuration = ringDuration,
        contact = contact,
        viaNumber = viaNumber,
        forwarded = forwarded
    )
}

/** 11 位手机号排成 138 0013 8000，更好读也更好认；其他号码原样返回。 */
fun formatDisplayNumber(raw: String): String {
    val text = raw.trim()
    val plus86 = text.startsWith("+86")
    val digits = text.filter(Char::isDigit)
    val local = when {
        plus86 && digits.length == 13 && digits.startsWith("86") -> digits.substring(2)
        else -> digits
    }
    if (local.length == 11 && local[0] == '1' && text.none { it.isLetter() }) {
        val body = "${local.substring(0, 3)} ${local.substring(3, 7)} ${local.substring(7)}"
        return if (plus86) "+86 $body" else body
    }
    return text
}

package com.airbridge.relay.core

enum class EventType(val wire: String) {
    SMS("sms"),
    NOTIFICATION("notification"),
    CALL("call"),
    MISSED_CALL("missed_call"),
    TEST("test");

    companion object {
        fun fromWire(value: String): EventType = entries.firstOrNull { it.wire == value } ?: NOTIFICATION
    }
}

/**
 * 一条待转发的事件。title / body 已经是可以直接展示的文本。
 *
 * @param source 短信为发送方号码，通知为包名，来电为固定字符串 "call"
 * @param code 识别出的验证码，没有则为 null
 * @param simSlot 卡槽对应的 subscriptionId，-1 表示未知
 */
data class RelayEvent(
    val type: EventType,
    val source: String,
    val title: String,
    val body: String,
    val code: String? = null,
    val simSlot: Int = -1,
    val timestamp: Long = System.currentTimeMillis()
)

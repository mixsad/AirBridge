package com.airbridge.relay.core

enum class EventType(val wire: String) {
    SMS("sms"),
    NOTIFICATION("notification"),
    CALL("call"),
    MISSED_CALL("missed_call"),
    TEXT("text"),
    TEST("test");

    companion object {
        fun fromWire(value: String): EventType = entries.firstOrNull { it.wire == value } ?: NOTIFICATION
    }
}

/**
 * 通知里携带的图片或动图，文件保存在应用内部目录。
 *
 * @param path 本地文件绝对路径
 * @param mime 图片类型，如 image/jpeg、image/gif
 * @param animated 是否为动图（GIF / 动态 WebP）
 * @param name 原始文件名，用于附件显示
 */
data class EventImage(
    val path: String,
    val mime: String,
    val width: Int,
    val height: Int,
    val animated: Boolean,
    val name: String
)

/**
 * 一条待转发的事件。title / body 已经是可以直接展示的文本。
 *
 * @param source 短信为发送方号码，通知为包名，来电为固定字符串 "call"
 * @param code 识别出的验证码，没有则为 null
 * @param simSlot 卡槽对应的 subscriptionId，-1 表示未知
 * @param image 通知里附带的图片或动图，没有则为 null
 */
data class RelayEvent(
    val type: EventType,
    val source: String,
    val title: String,
    val body: String,
    val code: String? = null,
    val simSlot: Int = -1,
    val timestamp: Long = System.currentTimeMillis(),
    val image: EventImage? = null,
    /** 原通知的 key，远程回复时用来找回原通知的快捷回复动作。 */
    val notificationKey: String? = null,
    /** 应用通知是否带快捷回复（RemoteInput）；短信设为 true，回复时再匹配系统短信通知。 */
    val replyable: Boolean = false
)

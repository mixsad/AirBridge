package com.airbridge.relay.receive

import kotlinx.serialization.Serializable

/**
 * ntfy WebSocket 推送下来的一条消息。
 *
 * 只声明用得到的字段，服务端新增字段会被 ignoreUnknownKeys 忽略。
 * `event` 除了 `message`，还有 `open`、`keepalive` 这类控制帧，需要过滤掉。
 */
@Serializable
internal data class NtfyAttachment(
    val name: String = "",
    val type: String = "",
    val size: Long = 0,
    val url: String = ""
)

@Serializable
internal data class NtfyMessage(
    val id: String = "",
    val time: Long = 0,
    val event: String = "",
    val topic: String = "",
    val message: String = "",
    val title: String = "",
    val priority: Int = 3,
    val tags: List<String> = emptyList(),
    val attachment: NtfyAttachment? = null
)

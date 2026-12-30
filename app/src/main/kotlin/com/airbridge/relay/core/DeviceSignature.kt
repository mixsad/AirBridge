package com.airbridge.relay.core

import com.airbridge.relay.BuildConfig
import com.airbridge.relay.data.DeviceTagOptions
import com.airbridge.relay.i18n.AppLanguage
import com.airbridge.relay.util.DeviceOem

/**
 * 转发消息时在正文末尾附带发送设备的信息，例如：
 * 来自：Xiaomi 15 Ultra · HyperOS 2.0.7 · Android 15
 * 主力机收到后据此分辨是哪一台备用机在发消息。
 */
object DeviceSignature {

    private const val SOURCE_PREFIX = "来自："

    /**
     * 拼接设备信息行；关闭或没有可用字段时返回 null。
     * [localize] 把整行交给当前语言翻译（例如英文界面输出 From: ...），默认原样返回。
     */
    fun tagLine(
        options: DeviceTagOptions,
        model: String,
        systemParts: List<String>,
        appVersion: String,
        localize: (String) -> String = { it }
    ): String? {
        if (!options.enabled) return null
        val parts = buildList {
            model.trim().takeIf { it.isNotEmpty() }?.let(::add)
            if (options.showSystem) {
                systemParts.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
                    .forEach { part -> if (part !in this) add(part) }
            }
            if (options.showApp && appVersion.isNotBlank()) add("AirBridge ${appVersion.trim()}")
        }
        if (parts.isEmpty()) return null
        return localize(SOURCE_PREFIX + parts.joinToString(" · "))
    }

    /** 当前设备实际会附带的设备信息行；关闭时返回 null。 */
    fun currentTag(options: DeviceTagOptions): String? = tagLine(
        options = options,
        model = DeviceOem.deviceModel.ifBlank { "Android" },
        systemParts = listOf(DeviceOem.osLabel, DeviceOem.androidLabel),
        appVersion = BuildConfig.VERSION_NAME,
        localize = AppLanguage::translate
    )

    /** 把设备信息追加到正文末尾；已经带有同一行时不重复追加。 */
    fun attach(event: RelayEvent, tag: String?): RelayEvent {
        if (tag.isNullOrBlank()) return event
        val body = event.body
        if (body == tag || body.endsWith("\n$tag")) return event
        val next = if (body.isBlank()) tag else "$body\n$tag"
        return event.copy(body = next)
    }

    /** 按当前设置给事件附上设备信息。 */
    fun applyCurrent(event: RelayEvent): RelayEvent = attach(event, currentTag(AppGraph.settings.deviceTag))
}

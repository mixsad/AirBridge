package com.airbridge.relay.send

import com.airbridge.relay.core.EventImage
import com.airbridge.relay.core.RelayEvent
import com.airbridge.relay.util.ImageStore
import java.io.File

/** 事件里是否带有一张仍存在的图片文件。 */
internal fun RelayEvent.liveImage(): EventImage? =
    image?.takeIf { it.path.isNotBlank() && File(it.path).exists() }

/** 不支持图片的通道：在正文里补一行 [图片]，至少让接收方知道原消息含图。 */
internal fun withImageMarker(body: String, hasImage: Boolean): String {
    if (!hasImage) return body
    val marker = "[图片]"
    if (body.contains(marker)) return body
    // 正文末尾带设备信息时，[图片] 放在设备信息之前，保持设备签名始终在最后一行
    val tag = runCatching {
        com.airbridge.relay.core.DeviceSignature.currentTag(com.airbridge.relay.core.AppGraph.settings.deviceTag)
    }.getOrNull()
    if (tag != null && body.endsWith("\n$tag")) {
        return body.removeSuffix("\n$tag") + "\n$marker\n$tag"
    }
    return if (body.isBlank()) marker else "$body\n$marker"
}

/** 上传时使用的文件名：保留可读部分并确保扩展名与 MIME 一致。 */
internal fun imageUploadName(image: EventImage): String {
    val ext = ImageStore.extFor(image.mime)
    val base = image.name.substringBeforeLast('.')
        .filter { it.code in 33..126 && it != '"' && it != '\\' }
        .take(40)
        .ifBlank { "airbridge" }
    return if (base.contains('.')) "$base.$ext" else "$base.$ext"
}

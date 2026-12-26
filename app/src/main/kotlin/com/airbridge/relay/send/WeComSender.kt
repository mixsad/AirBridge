package com.airbridge.relay.send

import android.content.Context
import android.util.Base64
import com.airbridge.relay.core.RelayEvent
import com.airbridge.relay.data.ChannelConfig
import com.airbridge.relay.util.ImageStore
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.security.MessageDigest

/** 企业微信群机器人。 */
class WeComSender : Sender {

    override val id = "wecom"
    override val displayName = "企业微信机器人"
    override val description = "企业微信群机器人 Webhook"

    override fun params() = listOf(
        ParamSpec("webhook", "Webhook 地址", "https://qyapi.weixin.qq.com/cgi-bin/webhook/send?key=...")
    )

    override fun guide() = listOf(
        GuideStep("在企业微信里建一个只有你自己的群。"),
        GuideStep(
            "群聊右上角 ··· → 添加群机器人 → 新建机器人。",
            "官方说明",
            "https://developer.work.weixin.qq.com/document/path/91770"
        ),
        GuideStep("复制 Webhook 地址，粘贴到下面。")
    )

    override fun tip() = "企业微信群机器人不支持签名校验，地址泄露就等于别人能往群里发消息，别公开分享。"

    override suspend fun send(context: Context, event: RelayEvent, config: ChannelConfig): SendResult {
        val webhook = config.params["webhook"].orEmpty()
        val image = event.liveImage()
        val imageBytes = image?.let { ImageStore.readBytes(it) }
        // 企业微信图片消息只支持 jpg/png 且体积有限制，动图和其他格式走文字标记
        val canSendImage = image != null && imageBytes != null && imageBytes.isNotEmpty() &&
            (image.mime == "image/jpeg" || image.mime == "image/png") && imageBytes.size <= 1_500_000
        val textBody = withImageMarker(event.body, image != null && !canSendImage)
        val payload = buildJsonObject {
            put("msgtype", "text")
            put("text", buildJsonObject { put("content", "${event.title}\n$textBody") })
        }

        val result = Http.postJson(webhook, payload.toString())
        if (!result.ok) return SendResult.Err(result.describe())
        val code = Sign.jsonInt(result.body, "errcode")
        if (code != null && code != 0) return SendResult.Err("企业微信返回 ${result.body.take(120)}")

        if (canSendImage && imageBytes != null) {
            // 图片作为第二条消息补发；失败不影响已经送达的文字，避免整条通道重试造成重复
            val imagePayload = buildJsonObject {
                put("msgtype", "image")
                put("image", buildJsonObject {
                    put("base64", Base64.encodeToString(imageBytes, Base64.NO_WRAP))
                    put("md5", md5Hex(imageBytes))
                })
            }
            Http.postJson(webhook, imagePayload.toString())
        }
        return SendResult.Ok
    }

    private fun md5Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("MD5").digest(bytes).joinToString("") { "%02x".format(it.toInt() and 0xFF) }
}

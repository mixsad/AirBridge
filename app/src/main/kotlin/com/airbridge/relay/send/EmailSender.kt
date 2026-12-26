package com.airbridge.relay.send

import android.content.Context
import com.airbridge.relay.core.RelayEvent
import com.airbridge.relay.data.ChannelConfig
import com.airbridge.relay.util.ImageStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Properties
import javax.activation.DataHandler
import javax.mail.Authenticator
import javax.mail.Message
import javax.mail.Part
import javax.mail.PasswordAuthentication
import javax.mail.Session
import javax.mail.Transport
import javax.mail.internet.InternetAddress
import javax.mail.internet.MimeBodyPart
import javax.mail.internet.MimeMessage
import javax.mail.internet.MimeMultipart
import javax.mail.util.ByteArrayDataSource

/** 邮箱：iOS 17+ 能从「邮件」里自动填充验证码，体验最接近原生短信。 */
class EmailSender : Sender {

    override val id = "email"
    override val displayName = "邮箱"
    override val description = "SMTP 发信；iOS 17+ 可在邮件里自动填充验证码"

    override fun params() = listOf(
        ParamSpec("host", "SMTP 服务器", "例如 smtp.qq.com、smtp.163.com"),
        ParamSpec("port", "端口", "465（SSL）或 587（STARTTLS），默认 465", required = false),
        ParamSpec("user", "账号", "完整邮箱地址"),
        ParamSpec("password", "授权码", "邮箱的 SMTP 授权码，不是登录密码", secret = true),
        ParamSpec("from", "发件人", "默认与账号相同", required = false),
        ParamSpec("to", "收件人", "iPhone 上登录的那个邮箱"),
        ParamSpec("security", "加密方式", "ssl / starttls / none，默认 ssl", required = false)
    )

    override fun guide() = listOf(
        GuideStep("在邮箱里开启 SMTP 服务，拿到「授权码」（不是登录密码）。"),
        GuideStep("把 SMTP 服务器、端口、账号、授权码填到下面；465 选 ssl，587 选 starttls。"),
        GuideStep("「收件人」填 iPhone 上登录的那个邮箱。")
    )

    override fun tip() = "QQ 邮箱：设置 → 账户 → 开启 POP3/SMTP 服务 → 生成授权码。" +
        "163 邮箱：设置 → POP3/SMTP/IMAP → 开启并获取授权码。" +
        "iOS 17+ 会在键盘上方自动填充邮件里的验证码。"

    override suspend fun send(context: Context, event: RelayEvent, config: ChannelConfig): SendResult =
        withContext(Dispatchers.IO) {
            val host = config.params["host"].orEmpty()
            val port = config.params["port"]?.toIntOrNull() ?: 465
            val user = config.params["user"].orEmpty()
            val password = config.params["password"].orEmpty()
            val from = config.params["from"]?.ifBlank { user } ?: user
            val to = config.params["to"].orEmpty()
            val security = config.params["security"]?.ifBlank { "ssl" } ?: "ssl"

            try {
                val props = Properties().apply {
                    put("mail.transport.protocol", "smtp")
                    put("mail.smtp.host", host)
                    put("mail.smtp.port", port.toString())
                    put("mail.smtp.auth", "true")
                    put("mail.smtp.connectiontimeout", "10000")
                    put("mail.smtp.timeout", "15000")
                    when (security) {
                        "ssl" -> put("mail.smtp.ssl.enable", "true")
                        "starttls" -> put("mail.smtp.starttls.enable", "true")
                    }
                }
                val session = Session.getInstance(props, object : Authenticator() {
                    override fun getPasswordAuthentication() = PasswordAuthentication(user, password)
                })
                val message = MimeMessage(session).apply {
                    setFrom(InternetAddress(from))
                    setRecipients(Message.RecipientType.TO, InternetAddress.parse(to))
                    subject = event.title
                    val image = event.liveImage()
                    val imageBytes = image?.let { ImageStore.readBytes(it) }
                    if (image != null && imageBytes != null && imageBytes.isNotEmpty()) {
                        val multipart = MimeMultipart("mixed")
                        multipart.addBodyPart(MimeBodyPart().apply { setText(event.body, "UTF-8") })
                        multipart.addBodyPart(MimeBodyPart().apply {
                            dataHandler = DataHandler(
                                ByteArrayDataSource(
                                    imageBytes,
                                    image.mime.ifBlank { "application/octet-stream" }
                                )
                            )
                            fileName = imageUploadName(image)
                            disposition = Part.ATTACHMENT
                        })
                        setContent(multipart)
                    } else {
                        setText(event.body, "UTF-8")
                    }
                }
                Transport.send(message)
                SendResult.Ok
            } catch (e: Exception) {
                SendResult.Err(e.message ?: e.javaClass.simpleName)
            }
        }
}

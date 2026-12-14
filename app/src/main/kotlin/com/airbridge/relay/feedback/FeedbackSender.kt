package com.airbridge.relay.feedback

import android.net.Uri
import android.os.Build
import com.airbridge.relay.BuildConfig
import com.airbridge.relay.send.Http
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

sealed interface FeedbackResult {
    data object Sent : FeedbackResult
    data class Failed(val message: String) : FeedbackResult
}

/**
 * 期望功能 / 定制 App 的反馈。
 *
 * 走 Cloudflare Worker 中转到作者邮箱：APK 里只放一个公开的 Worker 地址，
 * 邮件 API Key 留在服务端。**绝不能**把邮箱 SMTP 授权码打进安装包——
 * APK 可以被反编译，授权码会泄露并被拿去发垃圾邮件。
 *
 * 没配置端点时（本地构建默认如此），界面回退到「用邮件 App 发送」。
 */
object FeedbackSender {

    const val AUTHOR_EMAIL = "2980792623@qq.com"
    const val AUTHOR_GITHUB = "https://github.com/mixsad"
    const val REPO_URL = "https://github.com/mixsad/AirBridge"
    const val ISSUES_URL = "https://github.com/mixsad/AirBridge/issues"
    const val LICENSE_URL = "https://github.com/mixsad/AirBridge/blob/main/LICENSE"

    const val KIND_FEATURE = "feature"
    const val KIND_APP = "app"

    val endpoint: String get() = BuildConfig.FEEDBACK_ENDPOINT.trim()

    val configured: Boolean get() = endpoint.isNotBlank()

    @Serializable
    data class Draft(
        val kind: String,
        val content: String,
        val contact: String = ""
    )

    @Serializable
    private data class Payload(
        val kind: String,
        val content: String,
        val contact: String,
        val version: String,
        val versionCode: Int,
        val device: String,
        val sdk: Int,
        val submittedAt: Long,
        /** 蜜罐字段：正常客户端始终为空，机器人会填。 */
        val website: String = ""
    )

    @Serializable
    private data class ErrorBody(
        val error: String = "",
        val scope: String = "",
        @SerialName("retry_after_seconds") val retryAfterSeconds: Int = 0
    )

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    suspend fun send(installId: String, draft: Draft): FeedbackResult {
        if (!configured) return FeedbackResult.Failed("反馈通道还没配置")
        val payload = Payload(
            kind = draft.kind,
            content = draft.content.trim(),
            contact = draft.contact.trim(),
            version = BuildConfig.VERSION_NAME,
            versionCode = BuildConfig.VERSION_CODE,
            device = Build.MODEL.orEmpty(),
            sdk = Build.VERSION.SDK_INT,
            submittedAt = System.currentTimeMillis()
        )
        val result = runCatching {
            Http.postJson(
                endpoint,
                json.encodeToString(payload),
                mapOf("X-AirBridge-Install" to installId)
            )
        }.getOrElse { return FeedbackResult.Failed(it.message ?: "网络错误") }

        if (result.code == 429) return FeedbackResult.Failed(rateLimitMessage(result.body))
        return if (result.ok) FeedbackResult.Sent else FeedbackResult.Failed(result.describe())
    }

    private fun rateLimitMessage(body: String): String {
        val info = runCatching { json.decodeFromString<ErrorBody>(body) }.getOrNull()
        val rule = if (info?.scope == "day") "24 小时最多 4 条" else "每小时最多 2 条"
        val minutes = (((info?.retryAfterSeconds ?: 0) + 59) / 60).coerceAtLeast(1)
        return "发送太频繁：$rule。请 $minutes 分钟后再试。"
    }

    /** 没有配置 Worker 时的退路：打开邮件 App，正文已经填好。 */
    fun mailtoUri(draft: Draft): String {
        val subject = when (draft.kind) {
            KIND_APP -> "[AirBridge] 想请你做一个 App"
            else -> "[AirBridge] 期望功能"
        }
        val body = buildString {
            append(draft.content.trim())
            if (draft.contact.isNotBlank()) {
                append("\n\n联系方式：")
                append(draft.contact.trim())
            }
            append("\n\n---\n")
            append("App 版本：")
            append(BuildConfig.VERSION_NAME)
            append(" (")
            append(BuildConfig.VERSION_CODE)
            append(")\n机型：")
            append(Build.MODEL.orEmpty())
            append("（Android ")
            append(Build.VERSION.RELEASE)
            append("）")
        }
        return "mailto:$AUTHOR_EMAIL?subject=${Uri.encode(subject)}&body=${Uri.encode(body)}"
    }
}

package com.airbridge.relay.update

import android.content.Context
import com.airbridge.relay.BuildConfig
import com.airbridge.relay.core.AppGraph
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

/**
 * 每日检查更新时顺带发出的一次匿名心跳：只带随机安装编号的哈希、版本号和角色，
 * 用于按天统计活跃设备数。失败静默忽略，不重试、不影响更新流程。
 */
object DailyHeartbeat {

    private const val ENDPOINT = "https://37r52uw6to165r4txdp.traesite.cn/ping"

    private val client = OkHttpClient.Builder()
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(4, TimeUnit.SECONDS)
        .writeTimeout(4, TimeUnit.SECONDS)
        .build()

    private val jsonMedia = "application/json; charset=utf-8".toMediaType()

    suspend fun ping(context: Context) {
        withContext(Dispatchers.IO) {
            runCatching {
                val settings = AppGraph.settings
                val rawId = runCatching { settings.installId() }.getOrNull().orEmpty()
                if (rawId.isBlank()) return@runCatching
                val uid = sha256(rawId).take(32)
                val role = if (settings.receiver.enabled) "receiver" else "sender"
                val payload = buildString {
                    append("{\"uid\":\"")
                    append(uid)
                    append("\",\"ver\":\"")
                    append(BuildConfig.VERSION_NAME)
                    append("\",\"role\":\"")
                    append(role)
                    append("\"}")
                }
                val request = Request.Builder()
                    .url(ENDPOINT)
                    .post(payload.toRequestBody(jsonMedia))
                    .build()
                client.newCall(request).execute().use { response ->
                    response.body?.string()
                }
            }
        }
    }

    private fun sha256(text: String): String =
        MessageDigest.getInstance("SHA-256")
            .digest(text.toByteArray(Charsets.UTF_8))
            .joinToString("") { byte -> "%02x".format(byte) }
}

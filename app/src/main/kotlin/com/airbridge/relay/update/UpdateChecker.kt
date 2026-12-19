package com.airbridge.relay.update

import com.airbridge.relay.BuildConfig
import com.airbridge.relay.send.Http
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

sealed interface UpdateResult {
    data class Available(val release: ReleaseInfo) : UpdateResult
    data object UpToDate : UpdateResult
    data class Failed(val message: String) : UpdateResult
}

data class ReleaseInfo(
    val version: String,
    val name: String,
    val notes: String,
    val critical: Boolean = false
)

@Serializable
private data class GithubRelease(
    @SerialName("tag_name") val tagName: String = "",
    val name: String = "",
    val body: String = ""
)

/**
 * 检查更新：读 GitHub 最新的正式 Release，和本地版本比。
 *
 * 未登录的 GitHub API 每个 IP 每小时 60 次，手动点「检查更新」完全够用。
 * 下载统一跳到官网下载页：国内访问 GitHub 页面和下载链接经常打不开。
 */
object UpdateChecker {

    private const val API = "https://api.github.com/repos/mixsad/AirBridge/releases/latest"
    private const val SITE_URL = "https://37pgbq8yp7qr4h7a8xa.traesite.cn"

    /** 藏在发布说明里的不可见红标：渲染后看不见，只有更新检查会读取并把它从展示内容里去掉。 */
    private const val RED_MARKER = "<!--ab-red-ring:7c1e-->"

    /** 发布说明里带红标时视为强制更新。 */
    internal fun isRedMarked(notes: String): Boolean = notes.contains(RED_MARKER)

    internal fun stripRedMarker(notes: String): String =
        notes.replace(RED_MARKER, "").lines().joinToString("\n").trim()

    /** 官网下载页；检查失败等兜底场景仍可手动打开。 */
    val sitePage: String = SITE_URL

    val currentVersion: String get() = BuildConfig.VERSION_NAME

    /** App 内直接下载的官网 APK 地址；版本号只允许安全字符，异常时返回 null。 */
    fun downloadUrl(version: String): String? {
        val clean = version.trim().removePrefix("v")
        if (!clean.matches(Regex("[0-9A-Za-z._-]+"))) return null
        return "$SITE_URL/AirBridge-v$clean.apk"
    }

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    suspend fun check(): UpdateResult {
        val result = Http.getJson(
            API,
            mapOf(
                "Accept" to "application/vnd.github+json",
                "User-Agent" to "AirBridge/${BuildConfig.VERSION_NAME}"
            )
        )
        if (!result.ok) return UpdateResult.Failed(result.describe())

        val release = runCatching { json.decodeFromString<GithubRelease>(result.body) }.getOrNull()
            ?: return UpdateResult.Failed("GitHub 返回的内容无法解析")
        val latest = release.tagName.removePrefix("v").trim()
        if (latest.isBlank()) return UpdateResult.Failed("Release 里没有版本号")

        if (compareVersions(latest, BuildConfig.VERSION_NAME) <= 0) return UpdateResult.UpToDate

        val rawNotes = release.body.trim()
        return UpdateResult.Available(
            ReleaseInfo(
                version = latest,
                name = release.name.ifBlank { "AirBridge $latest" },
                notes = stripRedMarker(rawNotes),
                critical = isRedMarked(rawNotes)
            )
        )
    }

    /** 按点分段比较数字，`0.10.0` 大于 `0.9.9`；后缀（-beta 之类）不影响比较。 */
    internal fun compareVersions(a: String, b: String): Int {
        fun parts(value: String): List<Int> = value
            .removePrefix("v")
            .substringBefore('-')
            .substringBefore('+')
            .split('.')
            .map { it.toIntOrNull() ?: 0 }

        val left = parts(a)
        val right = parts(b)
        for (index in 0 until maxOf(left.size, right.size)) {
            val l = left.getOrElse(index) { 0 }
            val r = right.getOrElse(index) { 0 }
            if (l != r) return l.compareTo(r)
        }
        return 0
    }
}

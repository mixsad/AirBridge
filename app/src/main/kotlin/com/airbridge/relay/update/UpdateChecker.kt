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
    val pageUrl: String,
    val downloadUrl: String?
)

@Serializable
private data class GithubRelease(
    @SerialName("tag_name") val tagName: String = "",
    val name: String = "",
    val body: String = "",
    @SerialName("html_url") val htmlUrl: String = "",
    val assets: List<GithubAsset> = emptyList()
)

@Serializable
private data class GithubAsset(
    val name: String = "",
    @SerialName("browser_download_url") val downloadUrl: String = ""
)

/**
 * 检查更新：读 GitHub 最新的正式 Release，和本地版本比。
 *
 * 未登录的 GitHub API 每个 IP 每小时 60 次，手动点「检查更新」完全够用。
 * 国内网络访问 api.github.com 可能失败，界面要给出「手动打开 Release 页」的退路。
 */
object UpdateChecker {

    private const val API = "https://api.github.com/repos/mixsad/AirBridge/releases/latest"
    private const val RELEASES_PAGE = "https://github.com/mixsad/AirBridge/releases"

    val releasesPage: String = RELEASES_PAGE

    val currentVersion: String get() = BuildConfig.VERSION_NAME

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

        return UpdateResult.Available(
            ReleaseInfo(
                version = latest,
                name = release.name.ifBlank { "AirBridge $latest" },
                notes = release.body.trim(),
                pageUrl = release.htmlUrl.ifBlank { RELEASES_PAGE },
                downloadUrl = release.assets.firstOrNull { it.name.endsWith(".apk", true) }?.downloadUrl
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

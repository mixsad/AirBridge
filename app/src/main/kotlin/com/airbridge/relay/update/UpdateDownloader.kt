package com.airbridge.relay.update

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.Base64
import java.util.concurrent.TimeUnit

/** App 内下载更新包的状态。 */
sealed interface UpdateDownloadState {
    data object Idle : UpdateDownloadState

    data class Downloading(
        val version: String,
        val downloaded: Long,
        val total: Long
    ) : UpdateDownloadState {
        /** 服务端给了 Content-Length 时返回 0..1，否则 null。 */
        val fraction: Float?
            get() = if (total > 0) (downloaded.toFloat() / total).coerceIn(0f, 1f) else null
    }

    data class Verifying(val version: String) : UpdateDownloadState

    data class Ready(
        val version: String,
        val fileName: String,
        val apkPath: String
    ) : UpdateDownloadState

    data class Failed(
        val version: String,
        val message: String
    ) : UpdateDownloadState
}

/**
 * 在 App 内从官网下载更新包、校验签名，然后交给系统安装器。
 *
 * 下载完成后会校验包名、版本号和签名是否与当前 App 一致，避免损坏或被替换的安装包；
 * 系统安装确认弹窗无法跳过，用户仍需点一次「安装」。
 */
object UpdateDownloader {

    private const val APK_MIME = "application/vnd.android.package-archive"

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _state = MutableStateFlow<UpdateDownloadState>(UpdateDownloadState.Idle)
    val state: StateFlow<UpdateDownloadState> = _state.asStateFlow()

    private var job: Job? = null

    fun download(context: Context, release: ReleaseInfo) {
        val app = context.applicationContext
        job?.cancel()
        val url = UpdateChecker.downloadUrl(release.version)
        if (url == null) {
            _state.value = UpdateDownloadState.Failed(release.version, "版本号格式不正确，无法下载")
            return
        }
        _state.value = UpdateDownloadState.Downloading(release.version, 0, -1)
        job = scope.launch {
            val dir = File(app.cacheDir, "updates").apply { mkdirs() }
            val target = File(dir, "AirBridge-v${release.version}.apk")
            val part = File(dir, target.name + ".part")
            try {
                cleanupOtherFiles(dir, target.name, part.name)
                if (part.exists()) part.delete()
                if (target.exists()) target.delete()

                val request = Request.Builder()
                    .url(url)
                    .header("User-Agent", "AirBridge/${UpdateChecker.currentVersion}")
                    .get()
                    .build()
                val downloaded = client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) throw IOException("下载失败：HTTP ${response.code}")
                    val body = response.body ?: throw IOException("下载内容为空")
                    val total = body.contentLength()
                    var count = 0L
                    var lastPublish = 0L
                    body.byteStream().use { input ->
                        FileOutputStream(part).use { output ->
                            val buffer = ByteArray(64 * 1024)
                            while (true) {
                                if (!isActive) throw CancellationException()
                                val read = input.read(buffer)
                                if (read < 0) break
                                output.write(buffer, 0, read)
                                count += read
                                val now = System.currentTimeMillis()
                                if (now - lastPublish > 100 || (total > 0 && count >= total)) {
                                    lastPublish = now
                                    _state.value = UpdateDownloadState.Downloading(release.version, count, total)
                                }
                            }
                            output.flush()
                        }
                    }
                    if (total > 0 && count != total) throw IOException("下载不完整，请重试")
                    if (count <= 0) throw IOException("下载的文件为空")
                    count
                }
                if (downloaded <= 0) throw IOException("下载的文件为空")

                _state.value = UpdateDownloadState.Verifying(release.version)
                validateApk(app, part, release.version)
                if (target.exists()) target.delete()
                if (!part.renameTo(target)) {
                    part.copyTo(target, overwrite = true)
                    part.delete()
                }
                _state.value = UpdateDownloadState.Ready(release.version, target.name, target.absolutePath)
            } catch (_: CancellationException) {
                runCatching { part.delete() }
                if (_state.value is UpdateDownloadState.Downloading || _state.value is UpdateDownloadState.Verifying) {
                    _state.value = UpdateDownloadState.Idle
                }
            } catch (e: Exception) {
                runCatching { part.delete() }
                _state.value = UpdateDownloadState.Failed(release.version, e.message ?: "下载失败")
            }
        }
    }

    fun cancel() {
        job?.cancel()
        job = null
        _state.value = UpdateDownloadState.Idle
    }

    /** 丢弃当前下载缓存（例如换了新版本准备重新下载）。 */
    fun reset() {
        cancel()
    }

    fun readyFile(state: UpdateDownloadState.Ready): File? =
        File(state.apkPath).takeIf { it.exists() && it.length() > 0 }

    fun canInstall(context: Context): Boolean =
        context.packageManager.canRequestPackageInstalls()

    /** 打开系统「安装未知应用」授权页；失败则退回应用详情页。 */
    fun openInstallSettings(context: Context) {
        val app = context.applicationContext
        val direct = Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:${app.packageName}")
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val opened = runCatching { app.startActivity(direct) }.isSuccess
        if (!opened) {
            runCatching {
                app.startActivity(
                    Intent(
                        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.parse("package:${app.packageName}")
                    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
        }
    }

    /** 拉起系统安装器；返回失败原因，成功返回 null。 */
    fun install(context: Context, state: UpdateDownloadState.Ready): String? {
        val file = readyFile(state) ?: return "安装包已不存在，请重新下载"
        return try {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val intent = Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, APK_MIME)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            null
        } catch (e: Exception) {
            e.message ?: "无法打开系统安装器"
        }
    }

    private fun cleanupOtherFiles(dir: File, keepName: String, partName: String) {
        dir.listFiles()?.forEach { file ->
            if (file.name != keepName && file.name != partName) {
                runCatching { file.delete() }
            }
        }
    }

    private fun validateApk(context: Context, file: File, expectedVersion: String) {
        val pm = context.packageManager
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            PackageManager.GET_SIGNING_CERTIFICATES
        } else {
            @Suppress("DEPRECATION")
            PackageManager.GET_SIGNATURES
        }
        val archive = pm.getPackageArchiveInfo(file.absolutePath, flags)
            ?: throw IOException("安装包无法解析")
        if (archive.packageName != context.packageName) {
            throw IOException("安装包不是 AirBridge")
        }
        val archiveVersion = archive.versionName?.trim().orEmpty()
        if (archiveVersion.isNotBlank() && archiveVersion != expectedVersion) {
            throw IOException("安装包版本不匹配（$archiveVersion）")
        }
        val current = pm.getPackageInfo(context.packageName, flags)
        val archiveSignatures = signatureDigests(archive)
        val currentSignatures = signatureDigests(current)
        if (archiveSignatures.isEmpty() || currentSignatures.isEmpty() ||
            archiveSignatures.intersect(currentSignatures).isEmpty()
        ) {
            throw IOException("安装包签名与当前版本不一致")
        }
    }

    private fun signatureDigests(info: PackageInfo): Set<String> {
        val signatures = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val signingInfo = info.signingInfo ?: return emptySet()
            if (signingInfo.hasMultipleSigners()) {
                signingInfo.apkContentsSigners
            } else {
                signingInfo.signingCertificateHistory
            }
        } else {
            @Suppress("DEPRECATION")
            info.signatures
        } ?: return emptySet()
        return signatures.mapNotNull { signature ->
            runCatching { Base64.getEncoder().encodeToString(signature.toByteArray()) }.getOrNull()
        }.toSet()
    }
}

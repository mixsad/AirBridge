package com.airbridge.relay.transfer

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import java.io.File
import java.util.Locale

/**
 * 点开传输页收到的文件：APK 直接交给系统安装器，照片、视频、文档等交给系统默认的查看应用。
 * 本地保存的文件通过 FileProvider 分享成 content://，Android 10+ 的 MediaStore 文件沿用已有 uri。
 */
object TransferFileOpener {

    private const val APK_MIME = "application/vnd.android.package-archive"

    /** 打开文件；返回失败提示，成功返回 null。 */
    fun open(context: Context, name: String, path: String, uri: String?): String? {
        val app = context.applicationContext
        val isApk = name.endsWith(".apk", ignoreCase = true)
        val parsedUri = uri?.takeIf { it.isNotBlank() }?.let { runCatching { Uri.parse(it) }.getOrNull() }

        val contentUri: Uri = if (parsedUri != null) {
            val accessible = runCatching {
                app.contentResolver.openAssetFileDescriptor(parsedUri, "r")?.use { true } ?: false
            }.getOrDefault(false)
            if (!accessible) return "文件已被删除或移动"
            parsedUri
        } else {
            val file = resolveLocalFile(path, name) ?: return "文件已被删除或移动"
            runCatching {
                FileProvider.getUriForFile(app, "${app.packageName}.fileprovider", file)
            }.getOrElse { return "无法读取这个文件" }
        }

        val mime = resolveMime(app, name, parsedUri, isApk)
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(contentUri, mime)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            .apply { clipData = ClipData.newRawUri(name, contentUri) }

        return try {
            app.startActivity(intent)
            null
        } catch (_: ActivityNotFoundException) {
            if (isApk) "没有找到可用的安装器" else "手机上没有可以打开这类文件的应用"
        } catch (e: Exception) {
            e.message ?: "无法打开这个文件"
        }
    }

    private fun resolveLocalFile(path: String, name: String): File? {
        File(path).takeIf { it.exists() && it.isFile }?.let { return it }
        return File(path).parentFile?.let { dir -> File(dir, name).takeIf { it.exists() && it.isFile } }
    }

    private fun resolveMime(context: Context, name: String, uri: Uri?, isApk: Boolean): String {
        if (isApk) return APK_MIME
        if (uri != null) {
            runCatching { context.contentResolver.getType(uri) }
                .getOrNull()
                ?.takeIf { it.isNotBlank() && it != "application/octet-stream" }
                ?.let { return it }
        }
        val ext = name.substringAfterLast('.', "").lowercase(Locale.ROOT)
        return MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "*/*"
    }
}

package com.airbridge.relay.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.net.Uri
import android.util.LruCache
import com.airbridge.relay.core.EventImage
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

/**
 * 通知图片的本地存取：发送端图片放 relay_images，接收端图片放 inbox_images。
 *
 * 图片只保存在应用内部目录，随消息一起发送或展示，不会上传到第三方图床。
 */
object ImageStore {

    /** 单张图片上限，避免动图或超长截图占满内存和推送体积。 */
    const val MAX_BYTES = 5 * 1024 * 1024

    private const val MAX_DIMENSION = 1600
    private const val JPEG_QUALITY = 88

    private val downloadClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .build()
    }

    fun sendDir(context: Context): File =
        File(context.applicationContext.filesDir, "relay_images").apply { mkdirs() }

    fun inboxDir(context: Context): File =
        File(context.applicationContext.filesDir, "inbox_images").apply { mkdirs() }

    fun readBytes(image: EventImage): ByteArray? = runCatching {
        val file = File(image.path)
        if (!file.exists() || file.length() > MAX_BYTES) return null
        file.readBytes()
    }.getOrNull()

    fun delete(image: EventImage?) {
        image?.path?.let { runCatching { File(it).delete() } }
    }

    /** 清理超过保留时间的图片文件。 */
    fun purgeDir(context: Context, dir: File, cutoff: Long) {
        runCatching {
            dir.listFiles()?.forEach { file ->
                if (file.isFile && file.lastModified() < cutoff) file.delete()
            }
        }
    }

    fun clearDir(context: Context, dir: File) {
        runCatching {
            dir.listFiles()?.forEach { file -> if (file.isFile) file.delete() }
        }
    }

    fun saveBitmap(context: Context, bitmap: Bitmap, name: String = "image"): EventImage? {
        val scaled = scaleDown(bitmap, MAX_DIMENSION)
        val mime = "image/jpeg"
        val bytes = runCatching {
            // 通知图片统一转 JPEG：体积可控，透明区域铺白底避免变黑
            val opaque = if (scaled.hasAlpha()) compositeOnWhite(scaled) else scaled
            ByteArrayOutputStream().use { out ->
                opaque.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)
                out.toByteArray()
            }
        }.getOrNull() ?: return null
        val safeName = if (name.contains('.')) name else "$name.${extFor(mime)}"
        return saveBytes(bytes, mime, safeName, sendDir(context))
    }

    fun saveBytes(bytes: ByteArray, mimeHint: String, nameHint: String, dir: File): EventImage? {
        if (bytes.isEmpty() || bytes.size > MAX_BYTES) return null
        return runCatching {
            dir.mkdirs()
            val detected = detectMime(bytes, "")
            val mime = detected.ifEmpty {
                mimeHint.substringBefore(';').trim().let { if (it.isBlank() || it == "image/*") "image/jpeg" else it }
            }
            val ext = extFor(mime)
            val safeName = sanitizeName(nameHint).let { raw ->
                if (raw.substringAfterLast('.', "").isNotBlank()) raw else "$raw.$ext"
            }
            // 用内容哈希命名：同一张图重复回调不会存多份，去重也能识别是同一张图
            val hash = MessageDigest.getInstance("SHA-256").digest(bytes)
                .joinToString("") { "%02x".format(it.toInt() and 0xFF) }
                .take(20)
            val file = File(dir, "$hash.$ext")
            if (!file.exists()) file.writeBytes(bytes)
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            EventImage(
                path = file.absolutePath,
                mime = mime,
                width = bounds.outWidth.coerceAtLeast(0),
                height = bounds.outHeight.coerceAtLeast(0),
                animated = isAnimated(mime, bytes),
                name = safeName
            )
        }.getOrNull()
    }

    /** 从通知里的 content URI 读取原始字节，保留 GIF 动画。 */
    fun saveUri(context: Context, uri: Uri, mimeHint: String? = null, nameHint: String? = null): EventImage? {
        val bytes = runCatching {
            context.contentResolver.openInputStream(uri)?.use { input ->
                val out = ByteArrayOutputStream()
                val buffer = ByteArray(16 * 1024)
                var total = 0
                while (true) {
                    val read = input.read(buffer)
                    if (read <= 0) break
                    total += read
                    if (total > MAX_BYTES) return null
                    out.write(buffer, 0, read)
                }
                out.toByteArray()
            }
        }.getOrNull() ?: return null
        if (bytes.isEmpty()) return null
        val detected = detectMime(bytes, "")
        val hint = mimeHint?.takeIf { it.startsWith("image/") && it != "image/*" }
            ?: runCatching { context.contentResolver.getType(uri) }.getOrNull()
                ?.takeIf { it.startsWith("image/") && it != "image/*" }
        val resolvedMime = detected.ifEmpty { hint ?: return null }
        if (!resolvedMime.startsWith("image/")) return null
        val rawName = nameHint?.takeIf { it.isNotBlank() }
            ?: uri.lastPathSegment.orEmpty().substringAfterLast('/').ifBlank { "image.${extFor(resolvedMime)}" }
        return saveBytes(bytes, resolvedMime, rawName, sendDir(context))
    }

    /** 接收端下载 ntfy 附件里的图片，保存到 inbox_images。 */
    fun downloadInbox(context: Context, url: String, nameHint: String, mimeHint: String, token: String = ""): EventImage? {
        if (!url.startsWith("http://", ignoreCase = true) && !url.startsWith("https://", ignoreCase = true)) return null
        val bytes = runCatching {
            val builder = Request.Builder().url(url)
            if (token.isNotBlank()) builder.header("Authorization", "Bearer $token")
            downloadClient.newCall(builder.build()).execute().use { response ->
                if (!response.isSuccessful) return null
                val body = response.body ?: return null
                val declared = body.contentLength()
                if (declared > MAX_BYTES) return null
                val input = body.byteStream()
                val out = ByteArrayOutputStream()
                val buffer = ByteArray(16 * 1024)
                var total = 0
                while (true) {
                    val read = input.read(buffer)
                    if (read <= 0) break
                    total += read
                    if (total > MAX_BYTES) return null
                    out.write(buffer, 0, read)
                }
                out.toByteArray()
            }
        }.getOrNull() ?: return null
        if (bytes.isEmpty()) return null
        val mime = detectMime(bytes, "")
        // 下载到的不是可识别图片（如错误页面）时直接放弃，保留文字消息
        if (!mime.startsWith("image/")) return null
        val name = nameHint.ifBlank { "image.${extFor(mime)}" }
        return saveBytes(bytes, mime, name, inboxDir(context))
    }

    /** 给系统通知解码静态预览图（动图取第一帧）。 */
    fun decodeForNotification(path: String, maxDim: Int = 1080): Bitmap? =
        decodeStatic(File(path), maxDim)

    /** 列表缩略图 / 详情页静态解码，按需采样避免占用过多内存。 */
    fun decodeStatic(file: File, maxDim: Int): Bitmap? {
        if (!file.exists()) return null
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
            var sample = 1
            while (maxOf(bounds.outWidth, bounds.outHeight) / sample > maxDim * 2) sample *= 2
            val options = BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            BitmapFactory.decodeFile(file.absolutePath, options)
        }.getOrNull()
    }

    private val previewCache = object : LruCache<String, Bitmap>(12 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = (value.byteCount / 1024).coerceAtLeast(1)
    }

    /** 列表滚动时复用已解码的缩略图，避免来回滑动反复解码卡顿。 */
    fun decodeStaticCached(file: File, maxDim: Int): Bitmap? {
        if (!file.exists()) return null
        val key = "${file.absolutePath}|${file.lastModified()}|$maxDim"
        previewCache.get(key)?.let { return it }
        val bitmap = decodeStatic(file, maxDim) ?: return null
        previewCache.put(key, bitmap)
        return bitmap
    }

    fun aspectRatio(path: String): Float = runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) 0f
        else (bounds.outWidth.toFloat() / bounds.outHeight.toFloat()).coerceIn(0.2f, 4f)
    }.getOrDefault(0f)

    fun isAnimated(mime: String, bytes: ByteArray? = null): Boolean {
        if (mime == "image/gif") return true
        if (mime == "image/webp" && bytes != null) {
            return containsAscii(bytes, "ANIM") && containsAscii(bytes, "ANMF")
        }
        return false
    }

    fun detectMime(bytes: ByteArray, fallback: String = ""): String {
        if (bytes.size >= 6 && bytes[0] == 'G'.code.toByte() && bytes[1] == 'I'.code.toByte() &&
            bytes[2] == 'F'.code.toByte()
        ) return "image/gif"
        if (bytes.size >= 8 && bytes[0] == 0x89.toByte() && bytes[1] == 'P'.code.toByte() &&
            bytes[2] == 'N'.code.toByte() && bytes[3] == 'G'.code.toByte()
        ) return "image/png"
        if (bytes.size >= 3 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xD8.toByte() &&
            bytes[2] == 0xFF.toByte()
        ) return "image/jpeg"
        if (bytes.size >= 12 && bytes[0] == 'R'.code.toByte() && bytes[1] == 'I'.code.toByte() &&
            bytes[2] == 'F'.code.toByte() && bytes[3] == 'F'.code.toByte() &&
            bytes[8] == 'W'.code.toByte() && bytes[9] == 'E'.code.toByte() &&
            bytes[10] == 'B'.code.toByte() && bytes[11] == 'P'.code.toByte()
        ) return "image/webp"
        if (bytes.size >= 2 && bytes[0] == 'B'.code.toByte() && bytes[1] == 'M'.code.toByte()) return "image/bmp"
        if (bytes.size >= 12 && bytes[4] == 'f'.code.toByte() && bytes[5] == 't'.code.toByte() &&
            bytes[6] == 'y'.code.toByte() && bytes[7] == 'p'.code.toByte()
        ) {
            val brand = String(bytes, 8, 4, Charsets.US_ASCII).lowercase()
            if (brand == "heic" || brand == "heix" || brand == "hevc" || brand == "mif1") return "image/heic"
        }
        return fallback.substringBefore(';').trim()
    }

    fun extFor(mime: String): String = when (mime.lowercase()) {
        "image/gif" -> "gif"
        "image/png" -> "png"
        "image/webp" -> "webp"
        "image/bmp" -> "bmp"
        "image/heic", "image/heif" -> "heic"
        else -> "jpg"
    }

    fun isImageAttachment(type: String, name: String): Boolean {
        if (type.startsWith("image/", ignoreCase = true)) return true
        val ext = name.substringAfterLast('.', "").lowercase()
        return ext in setOf("jpg", "jpeg", "png", "gif", "webp", "bmp", "heic", "heif")
    }

    private fun scaleDown(bitmap: Bitmap, maxDim: Int): Bitmap {
        val maxSide = maxOf(bitmap.width, bitmap.height)
        if (maxSide <= maxDim) return bitmap
        val ratio = maxDim.toFloat() / maxSide.toFloat()
        val width = (bitmap.width * ratio).toInt().coerceAtLeast(1)
        val height = (bitmap.height * ratio).toInt().coerceAtLeast(1)
        return runCatching { Bitmap.createScaledBitmap(bitmap, width, height, true) }.getOrDefault(bitmap)
    }

    private fun compositeOnWhite(bitmap: Bitmap): Bitmap {
        val result = Bitmap.createBitmap(bitmap.width, bitmap.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(result)
        canvas.drawColor(Color.WHITE)
        canvas.drawBitmap(bitmap, 0f, 0f, null)
        return result
    }

    private fun sanitizeName(raw: String): String =
        raw.substringAfterLast('/').replace(Regex("[\\\\:*?\"<>|\\p{Cntrl}]"), "_").trim().ifBlank { "image" }

    private fun containsAscii(bytes: ByteArray, needle: String): Boolean {
        val target = needle.toByteArray(Charsets.US_ASCII)
        if (target.isEmpty() || bytes.size < target.size) return false
        outer@ for (i in 0..bytes.size - target.size) {
            for (j in target.indices) {
                if (bytes[i + j] != target[j]) continue@outer
            }
            return true
        }
        return false
    }
}

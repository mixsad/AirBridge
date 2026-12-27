package com.airbridge.relay.transfer

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import java.io.File
import java.io.FileOutputStream
import java.io.FilterOutputStream
import java.io.OutputStream

/** 接收 iPhone 上传的文件：Android 10+ 走 MediaStore 存到「下载 / AirBridge」，旧系统走公共下载目录。 */
object TransferStorage {

    data class Saved(
        val name: String,
        val size: Long,
        val path: String,
        val uri: String?
    )

    class Sink internal constructor(
        private val output: OutputStream,
        private val cleanup: () -> Unit,
        private val finish: (Long) -> Saved
    ) {
        private val counter = CountingOutputStream(output)

        fun write(buffer: ByteArray, offset: Int, count: Int) {
            counter.write(buffer, offset, count)
        }

        fun bytesWritten(): Long = counter.count

        fun commit(): Saved {
            counter.flush()
            counter.close()
            return finish(counter.count)
        }

        fun abort() {
            runCatching { counter.close() }
            runCatching { cleanup() }
        }
    }

    fun openSink(context: Context, requestedName: String, mime: String): Sink {
        val name = sanitizeName(requestedName)
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            openMediaStoreSink(context, name, mime)
        } else {
            openLegacySink(context, name)
        }
    }

    @androidx.annotation.RequiresApi(Build.VERSION_CODES.Q)
    private fun openMediaStoreSink(context: Context, name: String, mime: String): Sink {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, name)
            put(MediaStore.Downloads.MIME_TYPE, mime)
            put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/AirBridge")
            put(MediaStore.Downloads.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            ?: throw IllegalStateException("无法创建下载文件")
        val stream = resolver.openOutputStream(uri)
            ?: run {
                runCatching { resolver.delete(uri, null, null) }
                throw IllegalStateException("无法写入下载文件")
            }
        return Sink(
            output = stream,
            cleanup = { runCatching { resolver.delete(uri, null, null) } },
            finish = { size ->
                val done = ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }
                check(resolver.update(uri, done, null, null) > 0) { "无法保存下载文件" }
                val actual = runCatching {
                    resolver.query(uri, arrayOf(MediaStore.Downloads.DISPLAY_NAME), null, null, null)
                        ?.use { if (it.moveToFirst()) it.getString(0) else null }
                }.getOrNull() ?: name
                Saved(
                    name = actual,
                    size = size,
                    path = "下载/AirBridge/$actual",
                    uri = uri.toString()
                )
            }
        )
    }

    private fun openLegacySink(context: Context, name: String): Sink {
        val granted = ContextCompat.checkSelfPermission(
            context,
            android.Manifest.permission.WRITE_EXTERNAL_STORAGE
        ) == android.content.pm.PackageManager.PERMISSION_GRANTED
        val baseDir = if (granted) {
            File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "AirBridge")
        } else {
            File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir, "AirBridge")
        }
        if (!baseDir.exists() && !baseDir.mkdirs()) throw IllegalStateException("无法创建保存目录")
        val file = uniqueFile(baseDir, name)
        val stream = FileOutputStream(file)
        return Sink(
            output = stream,
            cleanup = { runCatching { file.delete() } },
            finish = { size ->
                Saved(
                    name = file.name,
                    size = size,
                    path = file.absolutePath,
                    uri = null
                )
            }
        )
    }

    fun sanitizeName(raw: String): String {
        val base = raw.substringAfterLast('/').substringAfterLast('\\').trim()
        val cleaned = buildString {
            for (ch in base) {
                when {
                    ch.code < 0x20 || ch.code == 0x7f -> Unit
                    ch in "<>:\"|?*" -> append('_')
                    else -> append(ch)
                }
            }
        }.trim().trim('.').take(120)
        return cleaned.ifBlank { "file" }
    }

    private fun uniqueFile(dir: File, name: String): File {
        var candidate = File(dir, name)
        if (!candidate.exists()) return candidate
        val dot = name.lastIndexOf('.')
        val stem = if (dot > 0) name.substring(0, dot) else name
        val ext = if (dot > 0) name.substring(dot) else ""
        var index = 1
        while (candidate.exists()) {
            candidate = File(dir, "$stem ($index)$ext")
            index++
        }
        return candidate
    }

    private class CountingOutputStream(output: OutputStream) : FilterOutputStream(output) {
        var count: Long = 0
            private set

        override fun write(b: Int) {
            out.write(b)
            count++
        }

        override fun write(b: ByteArray) {
            out.write(b)
            count += b.size
        }

        override fun write(b: ByteArray, off: Int, len: Int) {
            out.write(b, off, len)
            count += len
        }
    }
}

package com.airbridge.relay.transfer

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import java.io.File
import java.io.FileInputStream
import java.io.InputStream
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.URLEncoder
import java.net.UnknownHostException
import java.util.UUID

/** 对方手机共享出来的文件。 */
data class RemoteSharedFile(
    val id: String,
    val name: String,
    val size: Long,
    val mime: String
)

/** 准备发送给对方的文件。 */
data class OutboxFile(
    val id: String,
    val name: String,
    val size: Long,
    val mime: String,
    val uri: String,
    val status: OutboxStatus = OutboxStatus.Waiting
)

sealed interface OutboxStatus {
    data object Waiting : OutboxStatus
    data object Sent : OutboxStatus
    data class Failed(val message: String) : OutboxStatus
}

/** 上传或下载过程中的实时进度。 */
data class TransferProgress(
    val name: String,
    val done: Long,
    val total: Long
)

data class SavedDownload(
    val name: String,
    val path: String,
    val uri: String? = null,
    val size: Long = -1
)

/**
 * 扫码连接另一台手机后的接收端控制器：配对、拉取共享文件、上传和下载。
 *
 * 与 [TransferServer] 相反，这里作为客户端去连对方开启的局域网服务。
 */
object TransferClient {

    sealed interface State {
        data object Idle : State
        data class Connecting(val host: String, val port: Int) : State
        data class Connected(
            val host: String,
            val port: Int,
            val token: String,
            val device: String,
            val files: List<RemoteSharedFile>
        ) : State

        data class Failed(val message: String) : State
    }

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val sendLock = Mutex()
    private val downloadLock = Mutex()

    private val _state = MutableStateFlow<State>(State.Idle)
    val state: StateFlow<State> = _state.asStateFlow()

    private val _outbox = MutableStateFlow<List<OutboxFile>>(emptyList())
    val outbox: StateFlow<List<OutboxFile>> = _outbox.asStateFlow()

    private val _uploadProgress = MutableStateFlow<TransferProgress?>(null)
    val uploadProgress: StateFlow<TransferProgress?> = _uploadProgress.asStateFlow()

    private val _downloadProgress = MutableStateFlow<TransferProgress?>(null)
    val downloadProgress: StateFlow<TransferProgress?> = _downloadProgress.asStateFlow()

    private val _downloads = MutableStateFlow<List<SavedDownload>>(emptyList())
    val downloads: StateFlow<List<SavedDownload>> = _downloads.asStateFlow()

    private val _actionError = MutableStateFlow<String?>(null)
    val actionError: StateFlow<String?> = _actionError.asStateFlow()

    fun connect(host: String, port: Int, code: String) {
        TransferServer.stopIfRunning()
        _state.value = State.Connecting(host, port)
        _outbox.value = emptyList()
        _uploadProgress.value = null
        _downloadProgress.value = null
        _downloads.value = emptyList()
        _actionError.value = null
        scope.launch {
            try {
                val body = buildJsonObject { put("code", code) }.toString().toByteArray(Charsets.UTF_8)
                val response = LanHttp.request(
                    host,
                    port,
                    "POST",
                    "/api/pair",
                    mapOf("Content-Type" to "application/json; charset=utf-8"),
                    body
                )
                if (response.status !in 200..299) {
                    throw LanHttp.HttpException(response.status, errorMessage(response.body, "配对失败，请重新扫码"))
                }
                val obj = runCatching {
                    json.parseToJsonElement(response.body.toString(Charsets.UTF_8)) as? JsonObject
                }.getOrNull()
                val token = (obj?.get("token") as? JsonPrimitive)?.content.orEmpty()
                if (token.isBlank()) throw IllegalStateException("对方返回的内容无法解析")
                val device = (obj?.get("device") as? JsonPrimitive)?.content
                    ?.takeIf { it.isNotBlank() } ?: "另一台手机"
                val files = fetchFiles(host, port, token)
                if (_state.value is State.Connecting) {
                    _state.value = State.Connected(host, port, token, device, files)
                }
            } catch (e: Exception) {
                if (_state.value is State.Connecting) {
                    _state.value = State.Failed(friendlyError(e, "连接失败，请确认两台手机在同一个 Wi-Fi"))
                }
            }
        }
    }

    fun disconnect() {
        _state.value = State.Idle
        _outbox.value = emptyList()
        _uploadProgress.value = null
        _downloadProgress.value = null
        _downloads.value = emptyList()
        _actionError.value = null
    }

    /** 定时或手动刷新对方共享的文件列表。 */
    fun refresh() {
        val current = _state.value as? State.Connected ?: return
        scope.launch {
            try {
                val files = fetchFiles(current.host, current.port, current.token)
                val now = _state.value
                if (now is State.Connected && now.token == current.token && now.files != files) {
                    _state.value = now.copy(files = files)
                }
            } catch (e: Exception) {
                if (e is LanHttp.HttpException && e.status == 401 && _state.value is State.Connected) {
                    _state.value = State.Failed(e.message ?: "连接已失效，请重新扫码连接")
                }
            }
        }
    }

    fun addOutboxFiles(context: Context, uris: List<Uri>) {
        if (uris.isEmpty()) return
        val resolver = context.contentResolver
        val additions = uris.mapNotNull { uri ->
            runCatching {
                runCatching { resolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
                OutboxFile(
                    id = UUID.randomUUID().toString().take(8),
                    name = queryDisplayName(context, uri) ?: "文件",
                    size = querySize(context, uri),
                    mime = resolver.getType(uri)?.takeIf { it.isNotBlank() } ?: "application/octet-stream",
                    uri = uri.toString()
                )
            }.getOrNull()
        }
        if (additions.isNotEmpty()) _outbox.value = _outbox.value + additions
    }

    /** 依次发送队列里还在等待的文件；失败的文件留在列表里等用户点重试。 */
    fun sendPending(context: Context) {
        val connected = _state.value as? State.Connected ?: return
        val app = context.applicationContext
        scope.launch {
            sendLock.withLock {
                while (true) {
                    val next = _outbox.value.firstOrNull { it.status is OutboxStatus.Waiting } ?: break
                    try {
                        uploadOne(app, connected, next)
                        updateOutbox(next.id) { it.copy(status = OutboxStatus.Sent) }
                        _actionError.value = null
                    } catch (e: Exception) {
                        updateOutbox(next.id) { it.copy(status = OutboxStatus.Failed(friendlyError(e, "发送失败"))) }
                    } finally {
                        _uploadProgress.value = null
                    }
                }
            }
        }
    }

    fun retryOutboxFile(context: Context, id: String) {
        updateOutbox(id) { item ->
            if (item.status is OutboxStatus.Failed) item.copy(status = OutboxStatus.Waiting) else item
        }
        sendPending(context)
    }

    fun removeOutboxFile(id: String) {
        _outbox.value = _outbox.value.filterNot { it.id == id }
    }

    fun download(context: Context, file: RemoteSharedFile) {
        val connected = _state.value as? State.Connected ?: return
        if (!downloadLock.tryLock()) return
        val app = context.applicationContext
        scope.launch {
            var sink: TransferStorage.Sink? = null
            try {
                _actionError.value = null
                val path = "/api/download?t=${encode(connected.token)}&id=${encode(file.id)}"
                var currentSink: TransferStorage.Sink? = null
                val response = LanHttp.download(
                    host = connected.host,
                    port = connected.port,
                    path = path,
                    onStart = { total ->
                        val expected = if (total >= 0) total else file.size
                        _downloadProgress.value = TransferProgress(file.name, 0, expected)
                    }
                ) { buffer, offset, count ->
                    val target = currentSink ?: runCatching {
                        TransferStorage.openSink(app, file.name, file.mime)
                    }.getOrElse { e ->
                        throw IllegalStateException(e.message ?: "无法保存文件")
                    }.also {
                        currentSink = it
                        sink = it
                    }
                    target.write(buffer, offset, count)
                    val total = if (file.size >= 0) file.size else 0L
                    _downloadProgress.value = TransferProgress(file.name, target.bytesWritten(), total)
                }
                if (response.status !in 200..299) {
                    currentSink?.abort()
                    sink = null
                    throw LanHttp.HttpException(response.status, errorMessage(response.body, "下载失败"))
                }
                val target = currentSink ?: throw IllegalStateException("文件内容为空，无法保存")
                val saved = target.commit()
                sink = null
                val download = SavedDownload(saved.name, saved.path, saved.uri, saved.size)
                _downloads.value = listOf(download) + _downloads.value
            } catch (e: Exception) {
                runCatching { sink?.abort() }
                _actionError.value = friendlyError(e, "下载失败")
            } finally {
                _downloadProgress.value = null
                downloadLock.unlock()
            }
        }
    }

    fun clearActionError() {
        _actionError.value = null
    }

    private fun uploadOne(context: Context, connected: State.Connected, item: OutboxFile) {
        val resolver = context.contentResolver
        val uri = Uri.parse(item.uri)
        var tempFile: File? = null
        var input: InputStream? = null
        try {
            val total: Long
            if (item.size >= 0) {
                total = item.size
                input = resolver.openInputStream(uri) ?: throw IllegalStateException("读取不到这个文件")
            } else {
                val temp = File(context.cacheDir, "transfer-out-${item.id}.tmp")
                tempFile = temp
                resolver.openInputStream(uri)?.use { source ->
                    temp.outputStream().use { sink -> source.copyTo(sink) }
                } ?: throw IllegalStateException("读取不到这个文件")
                total = temp.length()
                input = FileInputStream(temp)
            }
            val stream = input
            val safeName = item.name.ifBlank { "file" }
            val path = "/api/upload?name=${encode(safeName)}"
            _uploadProgress.value = TransferProgress(safeName, 0, total)
            var lastUpdate = 0L
            val response = LanHttp.upload(
                host = connected.host,
                port = connected.port,
                path = path,
                headers = mapOf(
                    "X-AirBridge-Token" to connected.token,
                    "Content-Type" to item.mime
                ),
                length = total
            ) { output ->
                val buffer = ByteArray(64 * 1024)
                var sent = 0L
                while (true) {
                    val read = stream.read(buffer)
                    if (read <= 0) break
                    output.write(buffer, 0, read)
                    sent += read
                    val now = System.currentTimeMillis()
                    if (now - lastUpdate > 120 || sent == total) {
                        lastUpdate = now
                        _uploadProgress.value = TransferProgress(safeName, sent, total)
                    }
                }
            }
            if (response.status !in 200..299) {
                throw LanHttp.HttpException(response.status, errorMessage(response.body, "发送失败"))
            }
        } finally {
            runCatching { input?.close() }
            runCatching { tempFile?.delete() }
        }
    }

    private fun fetchFiles(host: String, port: Int, token: String): List<RemoteSharedFile> {
        val response = LanHttp.request(
            host,
            port,
            "GET",
            "/api/files",
            mapOf("X-AirBridge-Token" to token)
        )
        if (response.status == 401) {
            throw LanHttp.HttpException(401, "连接已失效，请让对方重新开启传输后扫码")
        }
        if (response.status !in 200..299) {
            throw LanHttp.HttpException(response.status, errorMessage(response.body, "读取文件列表失败"))
        }
        val root = runCatching {
            json.parseToJsonElement(response.body.toString(Charsets.UTF_8)) as? JsonObject
        }.getOrNull() ?: return emptyList()
        val array = root["files"] as? JsonArray ?: return emptyList()
        return array.mapNotNull { element ->
            val obj = element as? JsonObject ?: return@mapNotNull null
            val id = (obj["id"] as? JsonPrimitive)?.content ?: return@mapNotNull null
            RemoteSharedFile(
                id = id,
                name = (obj["name"] as? JsonPrimitive)?.content ?: "文件",
                size = (obj["size"] as? JsonPrimitive)?.longOrNull ?: -1L,
                mime = (obj["mime"] as? JsonPrimitive)?.content ?: "application/octet-stream"
            )
        }
    }

    private fun updateOutbox(id: String, transform: (OutboxFile) -> OutboxFile) {
        _outbox.value = _outbox.value.map { if (it.id == id) transform(it) else it }
    }

    private fun encode(value: String): String =
        URLEncoder.encode(value, "UTF-8").replace("+", "%20")

    private fun errorMessage(body: ByteArray, fallback: String): String {
        val text = runCatching { body.toString(Charsets.UTF_8) }.getOrDefault("")
        val parsed = runCatching {
            (json.parseToJsonElement(text) as? JsonObject)?.get("error") as? JsonPrimitive
        }.getOrNull()?.content
        return parsed?.takeIf { it.isNotBlank() } ?: fallback
    }

    private fun friendlyError(e: Exception, fallback: String): String = when (e) {
        is LanHttp.HttpException -> e.message?.takeIf { it.isNotBlank() } ?: fallback
        is SocketTimeoutException -> "连接超时，请确认两台手机在同一个 Wi-Fi"
        is ConnectException -> "连接不上对方，对方可能已关闭传输"
        is UnknownHostException -> "找不到对方的地址，请重新扫码"
        else -> e.message?.takeIf { it.isNotBlank() } ?: fallback
    }

    private fun queryDisplayName(context: Context, uri: Uri): String? =
        runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (index >= 0) cursor.getString(index)?.takeIf { it.isNotBlank() } else null
                } else {
                    null
                }
            }
        }.getOrNull()

    private fun querySize(context: Context, uri: Uri): Long =
        runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val index = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (index >= 0 && !cursor.isNull(index)) cursor.getLong(index) else -1L
                } else {
                    -1L
                }
            } ?: -1L
        }.getOrDefault(-1L)
}

package com.airbridge.relay.transfer

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import com.airbridge.relay.util.Notify
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketTimeoutException
import java.net.URLDecoder
import java.net.URLEncoder
import java.security.SecureRandom
import java.util.Collections
import java.util.UUID
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/** 局域网传输会话里共享给其他设备的文件。 */
data class SharedFile(
    val id: String,
    val name: String,
    val size: Long,
    val mime: String,
    val uri: String
)

/** 局域网收到的文件。 */
data class ReceivedFile(
    val name: String,
    val size: Long,
    val savedAt: Long,
    val path: String,
    val uri: String?
)

data class UploadProgress(
    val name: String,
    val uploaded: Long,
    val total: Long
)

/**
 * 局域网传文件：在 Wi-Fi 局域网内起一个临时 HTTP 服务。
 *
 * 手机浏览器打开页面后可以看备用机共享的文件（下载），也可以把手机里的文件上传过来。
 * 只在用户手动开启时运行，请求需要 6 位配对码或会话 token，停止后即刻失效。
 */
object TransferServer {

    sealed interface State {
        data object Stopped : State
        data object Starting : State
        data class Running(
            val address: String,
            val host: String,
            val port: Int,
            val token: String,
            val pairCode: String,
            val device: String
        ) : State

        data class Failed(val message: String) : State
    }

    private const val DEFAULT_PORT = 8787
    private const val MAX_HEADER_LINE = 8192
    private const val MAX_HEADERS = 64
    private const val MAX_PAIR_BODY = 2048
    private const val MAX_UPLOAD_BYTES = 20L * 1024 * 1024 * 1024
    private const val MAX_PAIR_FAILURES = 8

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val random = SecureRandom()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Any()

    private val _state = MutableStateFlow<State>(State.Stopped)
    val state: StateFlow<State> = _state.asStateFlow()

    private val _sharedFiles = MutableStateFlow<List<SharedFile>>(emptyList())
    val sharedFiles: StateFlow<List<SharedFile>> = _sharedFiles.asStateFlow()

    private val _receivedFiles = MutableStateFlow<List<ReceivedFile>>(emptyList())
    val receivedFiles: StateFlow<List<ReceivedFile>> = _receivedFiles.asStateFlow()

    private val _uploadProgress = MutableStateFlow<UploadProgress?>(null)
    val uploadProgress: StateFlow<UploadProgress?> = _uploadProgress.asStateFlow()

    private var serverSocket: ServerSocket? = null
    private var workers: ExecutorService? = null
    private var failedPairAttempts = 0
    private val pendingUploadNames = HashSet<String>()

    fun start(context: Context) {
        val app = context.applicationContext
        synchronized(lock) {
            if (_state.value is State.Running || _state.value is State.Starting) return
            _state.value = State.Starting
            failedPairAttempts = 0
            pendingUploadNames.clear()
        }
        scope.launch {
            try {
                val address = findLanAddress() ?: throw IllegalStateException("请先连接 Wi-Fi，并确认手机在局域网里")
                val socket = try {
                    ServerSocket(DEFAULT_PORT, 50, address)
                } catch (_: Exception) {
                    try {
                        ServerSocket(0, 50, address)
                    } catch (_: Exception) {
                        // 个别 ROM 不允许绑到具体地址时退回监听全部网卡，仍只广播上面选到的局域网地址
                        ServerSocket(0, 50)
                    }
                }
                val token = randomToken()
                val pairCode = randomCode()
                val device = Build.MODEL?.trim().orEmpty().ifBlank { "安卓备用机" }
                val running = State.Running(
                    address = "http://${address.hostAddress}:${socket.localPort}",
                    host = address.hostAddress.orEmpty(),
                    port = socket.localPort,
                    token = token,
                    pairCode = pairCode,
                    device = device
                )
                val executor = Executors.newCachedThreadPool()
                synchronized(lock) {
                    if (_state.value !is State.Starting) {
                        runCatching { socket.close() }
                        runCatching { executor.shutdownNow() }
                        return@launch
                    }
                    serverSocket = socket
                    workers = executor
                    _state.value = running
                }
                executor.execute { acceptLoop(socket, executor, app, running) }
            } catch (e: Exception) {
                synchronized(lock) {
                    _state.value = State.Failed(e.message ?: "无法开启局域网传输")
                }
            }
        }
    }

    fun stop() {
        val socket: ServerSocket?
        val executor: ExecutorService?
        synchronized(lock) {
            socket = serverSocket
            executor = workers
            serverSocket = null
            workers = null
            _state.value = State.Stopped
            _uploadProgress.value = null
            _sharedFiles.value = emptyList()
            pendingUploadNames.clear()
        }
        runCatching { socket?.close() }
        runCatching { executor?.shutdownNow() }
    }

    fun addSharedFile(context: Context, uri: Uri) {
        val resolver = context.contentResolver
        runCatching {
            resolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val name = queryDisplayName(context, uri) ?: "文件"
        val size = querySize(context, uri)
        val mime = resolver.getType(uri)?.takeIf { it.isNotBlank() } ?: "application/octet-stream"
        val file = SharedFile(
            id = UUID.randomUUID().toString().take(8),
            name = name,
            size = size,
            mime = mime,
            uri = uri.toString()
        )
        _sharedFiles.value = _sharedFiles.value + file
    }

    fun removeSharedFile(id: String) {
        _sharedFiles.value = _sharedFiles.value.filterNot { it.id == id }
    }

    /** 停止服务时可在设置变化等外部场景复用。 */
    fun stopIfRunning() {
        if (_state.value is State.Running || _state.value is State.Starting) stop()
    }

    private fun acceptLoop(
        server: ServerSocket,
        executor: ExecutorService,
        context: Context,
        running: State.Running
    ) {
        while (!server.isClosed) {
            val socket = try {
                server.accept()
            } catch (_: Exception) {
                break
            }
            try {
                executor.execute { handleClient(socket, context, running) }
            } catch (_: Exception) {
                runCatching { socket.close() }
                break
            }
        }
    }

    private fun handleClient(socket: Socket, context: Context, running: State.Running) {
        val input = BufferedInputStream(socket.getInputStream())
        val output = BufferedOutputStream(socket.getOutputStream())
        try {
            socket.soTimeout = 15_000
            val requestLine = readLine(input) ?: return
            val parts = requestLine.split(' ')
            if (parts.size < 2) {
                respondJson(output, 400, "Bad Request", errorJson("请求格式不正确"))
                return
            }
            val method = parts[0].uppercase()
            val (path, query) = splitTarget(parts[1])
            val headers = readHeaders(input) ?: run {
                respondJson(output, 431, "Request Header Fields Too Large", errorJson("请求头过大"))
                return
            }
            socket.soTimeout = 0

            when {
                method == "GET" && path == "/" -> servePage(context, output)
                method == "POST" && path == "/api/pair" -> handlePair(input, headers, output, running)
                method == "GET" && path == "/api/info" -> {
                    if (!authorized(query, headers, running)) return respondUnauthorized(output)
                    val body = buildJsonObject {
                        put("device", running.device)
                        put("address", running.address)
                    }.toString()
                    respondJson(output, 200, "OK", body)
                }

                method == "GET" && path == "/api/files" -> {
                    if (!authorized(query, headers, running)) return respondUnauthorized(output)
                    val files = _sharedFiles.value
                    val body = buildJsonObject {
                        put("files", buildJsonArray {
                            files.forEach { file ->
                                add(buildJsonObject {
                                    put("id", file.id)
                                    put("name", file.name)
                                    put("size", file.size)
                                    put("mime", file.mime)
                                })
                            }
                        })
                    }.toString()
                    respondJson(output, 200, "OK", body)
                }

                (method == "GET" || method == "HEAD") && path == "/api/download" -> {
                    if (!authorized(query, headers, running)) return respondUnauthorized(output)
                    handleDownload(context, output, query, method == "HEAD")
                }

                method == "POST" && path == "/api/upload" -> {
                    if (!authorized(query, headers, running)) return respondUnauthorized(output)
                    handleUpload(context, input, output, headers, query)
                }

                else -> respondJson(output, 404, "Not Found", errorJson("没有这个接口"))
            }
        } catch (_: SocketTimeoutException) {
            // 客户端连上后不说话，直接断开
        } catch (_: Exception) {
            runCatching { respondJson(output, 500, "Internal Server Error", errorJson("服务器内部错误")) }
        } finally {
            runCatching { output.flush() }
            runCatching { socket.close() }
        }
    }

    private fun servePage(context: Context, output: OutputStream) {
        val bytes = context.assets.open("transfer.html").use { it.readBytes() }
        writeHead(
            output,
            200,
            "OK",
            listOf(
                "Content-Type" to "text/html; charset=utf-8",
                "X-Content-Type-Options" to "nosniff",
                "Referrer-Policy" to "no-referrer"
            ),
            bytes.size.toLong()
        )
        output.write(bytes)
        output.flush()
    }

    private fun handlePair(
        input: InputStream,
        headers: Map<String, String>,
        output: OutputStream,
        running: State.Running
    ) {
        synchronized(lock) {
            if (failedPairAttempts >= MAX_PAIR_FAILURES) {
                respondJson(output, 429, "Too Many Requests", errorJson("尝试次数太多，请在备用机上关闭再重新开启传输"))
                return
            }
        }
        val length = headers["content-length"]?.toLongOrNull() ?: 0L
        if (length <= 0 || length > MAX_PAIR_BODY) {
            respondJson(output, 400, "Bad Request", errorJson("请求内容不正确"))
            return
        }
        val body = readExact(input, length.toInt()).toString(Charsets.UTF_8)
        val code = runCatching {
            val obj = json.parseToJsonElement(body) as? JsonObject
            (obj?.get("code") as? JsonPrimitive)?.content.orEmpty()
        }.getOrDefault("")
        if (code.trim() != running.pairCode) {
            synchronized(lock) { failedPairAttempts++ }
            respondJson(output, 403, "Forbidden", errorJson("配对码不正确，请再看一眼备用机上的数字"))
            return
        }
        synchronized(lock) { failedPairAttempts = 0 }
        val response = buildJsonObject {
            put("token", running.token)
            put("device", running.device)
        }.toString()
        respondJson(output, 200, "OK", response)
    }

    private fun handleDownload(context: Context, output: OutputStream, query: Map<String, String>, headOnly: Boolean) {
        val id = query["id"].orEmpty()
        val file = _sharedFiles.value.firstOrNull { it.id == id }
        if (file == null) {
            respondJson(output, 404, "Not Found", errorJson("文件不存在或已被移除"))
            return
        }
        val uri = Uri.parse(file.uri)
        val stream = try {
            context.contentResolver.openInputStream(uri)
        } catch (_: Exception) {
            null
        } ?: run {
            respondJson(output, 404, "Not Found", errorJson("读取不到这个文件"))
            return
        }
        stream.use { source ->
            val headers = mutableListOf(
                "Content-Type" to file.mime,
                "Content-Disposition" to "attachment; filename=\"${asciiFileName(file.name)}\"; filename*=UTF-8''${encodeFileName(file.name)}",
                "X-Content-Type-Options" to "nosniff"
            )
            val length = file.size.takeIf { it >= 0 }
            writeHead(output, 200, "OK", headers, length)
            if (headOnly) return
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val read = source.read(buffer)
                if (read <= 0) break
                output.write(buffer, 0, read)
            }
            output.flush()
        }
    }

    private fun handleUpload(
        context: Context,
        input: InputStream,
        output: OutputStream,
        headers: Map<String, String>,
        query: Map<String, String>
    ) {
        val length = headers["content-length"]?.toLongOrNull()
        if (length == null || length < 0) {
            respondJson(output, 411, "Length Required", errorJson("缺少文件大小"))
            return
        }
        if (length > MAX_UPLOAD_BYTES) {
            respondJson(output, 413, "Payload Too Large", errorJson("文件太大"))
            return
        }
        if (headers["expect"]?.equals("100-continue", ignoreCase = true) == true) {
            output.write("HTTP/1.1 100 Continue\r\n\r\n".toByteArray(Charsets.UTF_8))
            output.flush()
        }

        val requestedName = query["name"].orEmpty().ifBlank { "file" }
        val name = reserveReceivedName(requestedName)
        val mime = headers["content-type"]?.substringBefore(';')?.trim()
            ?.takeIf { it.isNotBlank() } ?: "application/octet-stream"
        val sink = try {
            TransferStorage.openSink(context, name, mime)
        } catch (e: Exception) {
            synchronized(lock) { pendingUploadNames.remove(name) }
            respondJson(output, 500, "Internal Server Error", errorJson(e.message ?: "无法保存文件"))
            return
        }

        try {
            var remaining = length
            val buffer = ByteArray(64 * 1024)
            var lastUpdate = 0L
            _uploadProgress.value = UploadProgress(name, 0, length)
            while (remaining > 0) {
                val want = minOf(buffer.size.toLong(), remaining).toInt()
                val read = input.read(buffer, 0, want)
                if (read <= 0) throw IOException("上传中断")
                sink.write(buffer, 0, read)
                remaining -= read
                val now = System.currentTimeMillis()
                if (now - lastUpdate > 120 || remaining == 0L) {
                    lastUpdate = now
                    _uploadProgress.value = UploadProgress(name, sink.bytesWritten(), length)
                }
            }
            val saved = sink.commit()
            val received = ReceivedFile(
                name = saved.name,
                size = saved.size,
                savedAt = System.currentTimeMillis(),
                path = saved.path,
                uri = saved.uri
            )
            synchronized(lock) {
                pendingUploadNames.remove(name)
                _receivedFiles.value = listOf(received) + _receivedFiles.value
            }
            _uploadProgress.value = null
            runCatching { Notify.transferReceived(context, saved.name, saved.path) }
            val body = buildJsonObject {
                put("ok", true)
                put("name", saved.name)
                put("size", saved.size)
            }.toString()
            respondJson(output, 200, "OK", body)
        } catch (e: Exception) {
            _uploadProgress.value = null
            sink.abort()
            synchronized(lock) { pendingUploadNames.remove(name) }
            respondJson(output, 500, "Internal Server Error", errorJson(e.message ?: "保存失败"))
        }
    }

    private fun reserveReceivedName(raw: String): String {
        synchronized(lock) {
            val base = TransferStorage.sanitizeName(raw)
            val existing = _receivedFiles.value.map { it.name }.toMutableSet().apply { addAll(pendingUploadNames) }
            var candidate = base
            if (candidate in existing) {
                val dot = base.lastIndexOf('.')
                val stem = if (dot > 0) base.substring(0, dot) else base
                val ext = if (dot > 0) base.substring(dot) else ""
                var index = 1
                while ("$stem ($index)$ext" in existing) index++
                candidate = "$stem ($index)$ext"
            }
            pendingUploadNames.add(candidate)
            return candidate
        }
    }

    private fun authorized(query: Map<String, String>, headers: Map<String, String>, running: State.Running): Boolean =
        query["t"] == running.token || headers["x-airbridge-token"] == running.token

    private fun respondUnauthorized(output: OutputStream) {
        respondJson(output, 401, "Unauthorized", errorJson("配对已失效，请重新输入配对码"))
    }

    private fun errorJson(message: String): String = buildJsonObject { put("error", message) }.toString()

    private fun respondJson(output: OutputStream, status: Int, reason: String, body: String) {
        val bytes = body.toByteArray(Charsets.UTF_8)
        writeHead(
            output,
            status,
            reason,
            listOf(
                "Content-Type" to "application/json; charset=utf-8",
                "X-Content-Type-Options" to "nosniff"
            ),
            bytes.size.toLong()
        )
        output.write(bytes)
        output.flush()
    }

    private fun writeHead(
        output: OutputStream,
        status: Int,
        reason: String,
        headers: List<Pair<String, String>>,
        contentLength: Long?
    ) {
        val builder = StringBuilder("HTTP/1.1 $status $reason\r\n")
        headers.forEach { (name, value) ->
            builder.append(name).append(": ").append(value).append("\r\n")
        }
        if (contentLength != null) {
            builder.append("Content-Length: ").append(contentLength).append("\r\n")
        }
        builder.append("Cache-Control: no-store\r\n")
        builder.append("Connection: close\r\n")
        builder.append("\r\n")
        output.write(builder.toString().toByteArray(Charsets.UTF_8))
        output.flush()
    }

    private fun readLine(input: InputStream): String? {
        val buffer = ByteArrayOutputStream()
        while (true) {
            val b = input.read()
            if (b == -1) {
                return if (buffer.size() == 0) null else buffer.toString(Charsets.UTF_8.name())
            }
            if (b == '\n'.code) break
            if (buffer.size() >= MAX_HEADER_LINE) throw IOException("请求行过长")
            if (b != '\r'.code) buffer.write(b)
        }
        return buffer.toString(Charsets.UTF_8.name())
    }

    private fun readHeaders(input: InputStream): Map<String, String>? {
        val headers = LinkedHashMap<String, String>()
        while (true) {
            val line = readLine(input) ?: return null
            if (line.isEmpty()) return headers
            if (headers.size >= MAX_HEADERS) return null
            val index = line.indexOf(':')
            if (index <= 0) continue
            val name = line.substring(0, index).trim().lowercase()
            val value = line.substring(index + 1).trim()
            headers[name] = value
        }
    }

    private fun readExact(input: InputStream, length: Int): ByteArray {
        val bytes = ByteArray(length)
        var offset = 0
        while (offset < length) {
            val read = input.read(bytes, offset, length - offset)
            if (read <= 0) throw IOException("请求体不完整")
            offset += read
        }
        return bytes
    }

    private fun splitTarget(target: String): Pair<String, Map<String, String>> {
        val index = target.indexOf('?')
        val path = if (index >= 0) target.substring(0, index) else target
        val query = LinkedHashMap<String, String>()
        if (index >= 0) {
            target.substring(index + 1).split('&').forEach { pair ->
                if (pair.isBlank()) return@forEach
                val eq = pair.indexOf('=')
                val key = URLDecoder.decode(if (eq >= 0) pair.substring(0, eq) else pair, "UTF-8")
                val value = URLDecoder.decode(if (eq >= 0) pair.substring(eq + 1) else "", "UTF-8")
                query[key] = value
            }
        }
        return path to query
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

    private fun encodeFileName(name: String): String =
        URLEncoder.encode(name, "UTF-8").replace("+", "%20")

    private fun asciiFileName(name: String): String =
        name.map { ch -> if (ch.code in 0x20..0x7e && ch != '"' && ch != '\\') ch else '_' }
            .joinToString("")
            .ifBlank { "file" }

    private fun randomToken(): String {
        val bytes = ByteArray(16)
        random.nextBytes(bytes)
        return bytes.joinToString("") { "%02x".format(it) }
    }

    private fun randomCode(): String = (100000 + random.nextInt(900000)).toString()

    /** 找当前 Wi-Fi / 以太网的局域网 IPv4；跳过移动数据、VPN 等接口。 */
    private fun findLanAddress(): Inet4Address? {
        // 优先用系统网络信息：运营商移动数据常分配 10.x 的 CGNAT 地址，也会被当成本地地址
        LanNetwork.findAddress()?.let { return it }
        val candidates = ArrayList<Pair<String, Inet4Address>>()
        val interfaces = runCatching { NetworkInterface.getNetworkInterfaces() }.getOrNull() ?: return null
        for (network in Collections.list(interfaces)) {
            val name = network.name.lowercase()
            if (!network.isUp || network.isLoopback) continue
            if (name.startsWith("lo") || name.startsWith("tun") || name.startsWith("tap") ||
                name.startsWith("ppp") || name.startsWith("rmnet") || name.startsWith("ccmni") ||
                name.startsWith("clat") || name.startsWith("pdp") || name.startsWith("v4-") ||
                name.startsWith("p2p") || name.startsWith("dummy") || name.contains("vpn")
            ) continue
            for (address in Collections.list(network.inetAddresses)) {
                if (address is Inet4Address && !address.isLoopbackAddress && address.isSiteLocalAddress) {
                    candidates.add(network.name.lowercase() to address)
                }
            }
        }
        val preferred = candidates.firstOrNull { (name, _) ->
            name.startsWith("wlan") || name.startsWith("wifi") || name.contains("wi-fi") ||
                name.startsWith("swlan") || name.startsWith("softap") || name.startsWith("ap") ||
                name.startsWith("eth") || name.startsWith("en") || name.startsWith("rndis")
        }
        // 没识别出接口名时，把 10.x 移动数据地址放到最后再考虑
        return preferred?.second
            ?: candidates.firstOrNull { (_, addr) -> !addr.hostAddress.orEmpty().startsWith("10.") }?.second
            ?: candidates.firstOrNull()?.second
    }
}

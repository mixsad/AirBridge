package com.airbridge.relay.transfer

import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.Socket

/**
 * 局域网传输用的最小 HTTP/1.1 客户端。
 *
 * App 保持「禁止明文流量」的全局策略，只有扫码连接另一台手机时直连局域网 IP；
 * 请求直接走 Socket，不放开明文 HTTP 策略。接口只覆盖传文件用到的几项。
 */
internal object LanHttp {

    class HttpException(val status: Int, message: String) : IOException(message)

    data class Response(val status: Int, val headers: Map<String, String>, val body: ByteArray)

    private const val CONNECT_TIMEOUT_MS = 6000
    private const val IO_TIMEOUT_MS = 30_000
    private const val MAX_JSON_BYTES = 4 * 1024 * 1024

    fun request(
        host: String,
        port: Int,
        method: String,
        path: String,
        headers: Map<String, String> = emptyMap(),
        body: ByteArray? = null
    ): Response = withSocket(host, port) { input, output ->
        writeRequest(output, method, path, host, port, headers, body?.size?.toLong())
        if (body != null) output.write(body)
        output.flush()
        val head = readHead(input)
        Response(head.status, head.headers, readBody(input, head.headers))
    }

    fun upload(
        host: String,
        port: Int,
        path: String,
        headers: Map<String, String>,
        length: Long,
        writeBody: (OutputStream) -> Unit
    ): Response = withSocket(host, port) { input, output ->
        writeRequest(output, "POST", path, host, port, headers, length)
        output.flush()
        writeBody(output)
        output.flush()
        val head = readHead(input)
        Response(head.status, head.headers, readBody(input, head.headers))
    }

    /** 流式下载：先回调总长度，再把每一块数据交给调用方；非 2xx 时把响应体返回。 */
    fun download(
        host: String,
        port: Int,
        path: String,
        headers: Map<String, String> = emptyMap(),
        onStart: (Long) -> Unit = {},
        onData: (ByteArray, Int, Int) -> Unit
    ): Response = withSocket(host, port) { input, output ->
        writeRequest(output, "GET", path, host, port, headers, null)
        output.flush()
        val head = readHead(input)
        if (head.status !in 200..299) {
            return@withSocket Response(head.status, head.headers, readBody(input, head.headers))
        }
        val length = head.headers["content-length"]?.toLongOrNull() ?: -1L
        onStart(length)
        val buffer = ByteArray(64 * 1024)
        if (length >= 0) {
            var remaining = length
            while (remaining > 0) {
                val want = minOf(buffer.size.toLong(), remaining).toInt()
                val read = input.read(buffer, 0, want)
                if (read <= 0) throw IOException("下载中断")
                onData(buffer, 0, read)
                remaining -= read
            }
        } else {
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                onData(buffer, 0, read)
            }
        }
        Response(head.status, head.headers, ByteArray(0))
    }

    private inline fun <T> withSocket(
        host: String,
        port: Int,
        block: (BufferedInputStream, BufferedOutputStream) -> T
    ): T {
        val socket = Socket()
        try {
            // 有 Wi-Fi / 以太网时强制走局域网，避免移动数据、VPN 或代理把连接带偏
            LanNetwork.bind(socket)
            socket.connect(InetSocketAddress(host, port), CONNECT_TIMEOUT_MS)
            socket.soTimeout = IO_TIMEOUT_MS
            val input = BufferedInputStream(socket.getInputStream())
            val output = BufferedOutputStream(socket.getOutputStream())
            return block(input, output)
        } finally {
            runCatching { socket.close() }
        }
    }

    private fun writeRequest(
        output: OutputStream,
        method: String,
        path: String,
        host: String,
        port: Int,
        headers: Map<String, String>,
        contentLength: Long?
    ) {
        val builder = StringBuilder()
        builder.append(method).append(' ').append(path).append(" HTTP/1.1\r\n")
        builder.append("Host: ").append(host).append(':').append(port).append("\r\n")
        builder.append("Connection: close\r\n")
        headers.forEach { (name, value) ->
            builder.append(name).append(": ").append(value).append("\r\n")
        }
        if (contentLength != null) {
            builder.append("Content-Length: ").append(contentLength).append("\r\n")
        }
        builder.append("\r\n")
        output.write(builder.toString().toByteArray(Charsets.UTF_8))
    }

    private data class Head(val status: Int, val headers: Map<String, String>)

    private fun readHead(input: InputStream): Head {
        val statusLine = readLine(input) ?: throw IOException("连接已断开")
        val parts = statusLine.split(' ')
        if (parts.size < 2) throw IOException("对方返回的内容无法解析")
        val status = parts[1].toIntOrNull() ?: throw IOException("对方返回的内容无法解析")
        val headers = LinkedHashMap<String, String>()
        while (true) {
            val line = readLine(input) ?: break
            if (line.isEmpty()) break
            val index = line.indexOf(':')
            if (index > 0) {
                headers[line.substring(0, index).trim().lowercase()] = line.substring(index + 1).trim()
            }
        }
        return Head(status, headers)
    }

    private fun readBody(input: InputStream, headers: Map<String, String>): ByteArray {
        val length = headers["content-length"]?.toLongOrNull()
        if (length != null && length >= 0) {
            if (length > MAX_JSON_BYTES) return ByteArray(0)
            val bytes = ByteArray(length.toInt())
            var offset = 0
            while (offset < bytes.size) {
                val read = input.read(bytes, offset, bytes.size - offset)
                if (read <= 0) break
                offset += read
            }
            return if (offset == bytes.size) bytes else bytes.copyOf(offset)
        }
        val buffer = ByteArrayOutputStream()
        val chunk = ByteArray(8192)
        while (buffer.size() < MAX_JSON_BYTES) {
            val read = input.read(chunk)
            if (read <= 0) break
            buffer.write(chunk, 0, read)
        }
        return buffer.toByteArray()
    }

    private fun readLine(input: InputStream): String? {
        val buffer = ByteArrayOutputStream()
        while (true) {
            val b = input.read()
            if (b == -1) {
                return if (buffer.size() == 0) null else buffer.toString(Charsets.UTF_8.name())
            }
            if (b == '\n'.code) break
            if (b != '\r'.code) buffer.write(b)
        }
        return buffer.toString(Charsets.UTF_8.name())
    }
}

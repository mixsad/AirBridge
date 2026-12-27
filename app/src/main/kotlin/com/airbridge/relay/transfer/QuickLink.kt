package com.airbridge.relay.transfer

import android.net.Network
import android.net.Uri
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.Response
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.Proxy
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLContext
import javax.net.ssl.X509TrustManager

internal fun ByteArray.hex() = joinToString("") { (it.toInt() and 255).toString(16).padStart(2, '0') }

internal data class QuickLink(val ip: String, val port: Int, val pin: String, val name: String, val key: String) {
    companion object {
        private val secret = Regex("[0-9a-f]{64}")

        fun parse(raw: String): QuickLink? = runCatching {
            val uri = Uri.parse(raw)
            require(uri.scheme == "airbridge" && uri.authority == "quick")
            val ip = uri.getQueryParameter("ip")!!
            require(ip.matches(Regex("""\d{1,3}(\.\d{1,3}){3}""")))
            require(InetAddress.getByName(ip).let { it is Inet4Address && it.isSiteLocalAddress })
            val port = uri.getQueryParameter("port")!!.toInt()
            require(port in 1024..65535)
            val pin = uri.getQueryParameter("pin")!!
            val invite = uri.getQueryParameter("invite")!!
            require(secret.matches(pin) && secret.matches(invite))
            QuickLink(ip, port, pin, uri.getQueryParameter("name").orEmpty().take(36).ifBlank { "AirBridge" }, invite)
        }.getOrNull()

        fun newKey() = ByteArray(32).also { SecureRandom().nextBytes(it) }.hex()
    }

    // 只有地址失效时才询问局域网。发现结果只是候选地址，连接仍须通过完整证书校验。
    fun discover(network: Network): QuickLink? = runCatching {
        DatagramSocket().use { socket ->
            if (android.os.Build.VERSION.SDK_INT >= 22) network.bindSocket(socket) else return null
            socket.broadcast = true
            socket.soTimeout = 1200
            val query = "ABQ1:${pin.take(20)}".toByteArray()
            socket.send(DatagramPacket(query, query.size, InetAddress.getByName("255.255.255.255"), 43878))
            val reply = DatagramPacket(ByteArray(64), 64)
            socket.receive(reply)
            val text = String(reply.data, 0, reply.length)
            require(reply.address.isSiteLocalAddress && text.startsWith("ABQ1:"))
            val nextPort = text.substringAfter(':').toInt()
            require(nextPort in 1024..65535)
            copy(ip = reply.address.hostAddress!!, port = nextPort)
        }
    }.getOrNull()
}

/** 专用客户端，固定扫码得到的证书，只走本机 Wi-Fi / 以太网，不走默认代理或跳转。 */
internal class QuickConnection(val link: QuickLink, val network: Network) {
    private val trust = object : X509TrustManager {
        override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
        override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String) {
            throw CertificateException()
        }
        override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String) {
            val cert = chain.firstOrNull() ?: throw CertificateException()
            cert.checkValidity()
            if (MessageDigest.getInstance("SHA-256").digest(cert.encoded).hex() != link.pin) {
                throw CertificateException("Unexpected AirBridge identity")
            }
        }
    }
    private val tls = SSLContext.getInstance("TLS").apply { init(null, arrayOf(trust), null) }
    private val http = OkHttpClient.Builder()
        .sslSocketFactory(tls.socketFactory, trust)
        .socketFactory(network.socketFactory)
        .proxy(Proxy.NO_PROXY)
        .dns(object : okhttp3.Dns { override fun lookup(hostname: String) = listOf(InetAddress.getByName(link.ip)) })
        .followRedirects(false).followSslRedirects(false).retryOnConnectionFailure(false)
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(32, TimeUnit.SECONDS).writeTimeout(35, TimeUnit.SECONDS)
        .build()

    fun request(
        route: String, params: Map<String, String> = emptyMap(), body: RequestBody? = null,
        claimKey: String? = null
    ): Response {
        val url = "https://quick.airbridge.local:${link.port}/$route".toHttpUrl().newBuilder()
        params.forEach { (k, v) -> url.addQueryParameter(k, v) }
        val request = Request.Builder().url(url.build()).header("Authorization", "Bearer ${link.key}")
        if (claimKey != null) request.header("X-Phone-Key", claimKey)
        if (body != null) request.post(body)
        return http.newCall(request.build()).execute()
    }

    fun close() {
        http.dispatcher.cancelAll()
        http.connectionPool.evictAll()
    }
}

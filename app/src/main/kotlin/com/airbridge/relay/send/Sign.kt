package com.airbridge.relay.send

import android.util.Base64
import org.json.JSONObject
import java.net.URLEncoder
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

object Sign {

    fun hmacSha256Base64(key: String, data: String): String {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(key.toByteArray(Charsets.UTF_8), "HmacSHA256"))
        return Base64.encodeToString(mac.doFinal(data.toByteArray(Charsets.UTF_8)), Base64.NO_WRAP)
    }

    fun hmacSha256Hex(key: String, data: String): String {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(key.toByteArray(Charsets.UTF_8), "HmacSHA256"))
        return mac.doFinal(data.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }
    }

    fun urlEncode(value: String): String = URLEncoder.encode(value, "UTF-8")

    /** 读取响应体里的整数字段，缺失或解析失败返回 null。 */
    fun jsonInt(body: String, name: String): Int? =
        runCatching { JSONObject(body).optInt(name, Int.MIN_VALUE) }.getOrNull()
            ?.takeIf { it != Int.MIN_VALUE }

    fun jsonBool(body: String, name: String): Boolean? =
        runCatching { JSONObject(body).optBoolean(name) }.getOrNull()
}

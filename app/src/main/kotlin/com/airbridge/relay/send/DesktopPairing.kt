package com.airbridge.relay.send

import android.util.Base64
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** 电脑端二维码里的配对信息。 */
@Serializable
data class DesktopPairing(
    val app: String = "",
    val v: Int = 0,
    val server: String = "https://ntfy.sh",
    val topic: String = "",
    val key: String = "",
    val name: String = "",
    val token: String = ""
) {
    fun valid(): Boolean {
        if (app != APP_TAG || v != 1) return false
        if (!server.startsWith("https://")) return false
        if (topic.isBlank() || !TOPIC_REGEX.matches(topic)) return false
        if (name.length > 80) return false
        val keyBytes = runCatching { Base64.decode(key, Base64.DEFAULT) }.getOrNull() ?: return false
        return keyBytes.size == 32
    }

    fun toParams(): Map<String, String> = buildMap {
        put("server", server.trimEnd('/'))
        put("topic", topic)
        put("key", key)
        put("name", name.ifBlank { "AirBridge Desktop" })
        put("pairedAt", System.currentTimeMillis().toString())
        if (token.isNotBlank()) put("token", token)
    }

    companion object {
        const val APP_TAG = "airbridge-desktop"
        private val TOPIC_REGEX = Regex("[A-Za-z0-9_-]+")
        private val json = Json { ignoreUnknownKeys = true }

        fun parse(raw: String): DesktopPairing? {
            val parsed = runCatching { json.decodeFromString<DesktopPairing>(raw.trim()) }.getOrNull()
            return parsed?.takeIf { it.valid() }
        }
    }
}

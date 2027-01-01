package com.airbridge.relay.reply

import android.content.Context
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** 发送端记下的可回复消息：接收端回传的 messageId 对应回原短信或原通知。 */
@Serializable
internal data class ReplyTarget(
    val messageId: String,
    val type: String,
    val source: String,
    val title: String,
    val body: String,
    val notificationKey: String? = null,
    val createdAt: Long
)

/**
 * 发送端的回复目标存储（SharedPreferences）。
 *
 * 只保留最近 24 小时、最多 80 条已成功推送的消息，避免数据库升级；同时保存最近处理过的
 * 指令 nonce，用来拦截重放。
 */
internal object ReplyStore {
    private const val PREFS = "airbridge_reply"
    private const val KEY_TARGETS = "targets"
    private const val KEY_NONCES = "nonces"
    private const val MAX_TARGETS = 80
    private const val MAX_NONCES = 120

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    @Serializable
    private data class SeenNonce(val nonce: String, val at: Long)

    @Synchronized
    fun remember(context: Context, target: ReplyTarget) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val now = System.currentTimeMillis()
        val kept = readTargets(prefs)
            .filter { it.messageId != target.messageId && now - it.createdAt <= ReplyProtocol.TARGET_TTL_MILLIS }
            .take(MAX_TARGETS - 1)
        val next = (listOf(target) + kept).take(MAX_TARGETS)
        prefs.edit().putString(KEY_TARGETS, json.encodeToString(next)).apply()
    }

    @Synchronized
    fun find(context: Context, messageId: String): ReplyTarget? {
        val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val now = System.currentTimeMillis()
        val targets = readTargets(prefs)
        val fresh = targets.filter { now - it.createdAt <= ReplyProtocol.TARGET_TTL_MILLIS }
        if (fresh.size != targets.size) {
            prefs.edit().putString(KEY_TARGETS, json.encodeToString(fresh)).apply()
        }
        return fresh.firstOrNull { it.messageId == messageId }
    }

    /** 返回 true 表示这个 nonce 第一次出现；重放或过期返回 false。 */
    @Synchronized
    fun acceptNonce(context: Context, nonce: String, now: Long = System.currentTimeMillis()): Boolean {
        val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val seen = readNonces(prefs).filter { now - it.at <= ReplyProtocol.NONCE_TTL_MILLIS }
        if (seen.any { it.nonce == nonce }) return false
        val next = (seen + SeenNonce(nonce, now)).take(MAX_NONCES)
        prefs.edit().putString(KEY_NONCES, json.encodeToString(next)).apply()
        return true
    }

    private fun readTargets(prefs: android.content.SharedPreferences): List<ReplyTarget> =
        prefs.getString(KEY_TARGETS, null)
            ?.let { raw -> runCatching { json.decodeFromString<List<ReplyTarget>>(raw) }.getOrNull() }
            .orEmpty()

    private fun readNonces(prefs: android.content.SharedPreferences): List<SeenNonce> =
        prefs.getString(KEY_NONCES, null)
            ?.let { raw -> runCatching { json.decodeFromString<List<SeenNonce>>(raw) }.getOrNull() }
            .orEmpty()
}

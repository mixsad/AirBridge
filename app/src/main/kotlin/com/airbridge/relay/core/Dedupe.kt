package com.airbridge.relay.core

/** 进程内去重：同来源同内容在窗口期内只转发一次（长短信分段、重复广播都会命中）。 */
object Dedupe {
    private const val MAX_ENTRIES = 500

    private val seen = object : LinkedHashMap<String, Long>(MAX_ENTRIES, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Long>?): Boolean = size > MAX_ENTRIES
    }

    @Synchronized
    fun isDuplicate(event: RelayEvent, windowSeconds: Int): Boolean {
        if (windowSeconds <= 0) return false
        // 图片消息正文可能都是 [图片]，把图片文件标识也算进 key，避免连续图片被误判重复
        val imageKey = event.image?.path?.substringAfterLast('/').orEmpty()
        val key = "${event.type.wire}|${event.source}|${event.body.hashCode()}|$imageKey"
        val now = System.currentTimeMillis()
        val last = seen[key]
        if (last != null && now - last < windowSeconds * 1000L) return true
        seen[key] = now
        return false
    }
}

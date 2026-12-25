package com.airbridge.relay.core

import com.airbridge.relay.data.Rules
import java.util.Calendar

object RuleEngine {

    /** 返回 null 表示这条事件不需要转发。 */
    fun evaluate(event: RelayEvent, rules: Rules, now: Long = System.currentTimeMillis()): RelayEvent? {
        if (rules.paused) return null
        // 手动测试推送只验证通道，不受关键词、包名、免打扰规则影响
        if (event.type == EventType.TEST) return event
        when (event.type) {
            EventType.SMS -> if (!rules.smsEnabled) return null
            EventType.NOTIFICATION -> if (!rules.notificationEnabled) return null
            EventType.CALL, EventType.MISSED_CALL -> if (!rules.callEnabled) return null
            EventType.TEST -> Unit
        }

        if (event.type == EventType.NOTIFICATION && !acceptPackage(event.source, rules)) return null

        val text = "${event.title}\n${event.body}"
        if (rules.keywordExclude.any { it.isNotBlank() && text.contains(it, ignoreCase = true) }) return null
        val include = rules.keywordInclude.filter { it.isNotBlank() }
        if (include.isNotEmpty() && include.none { text.contains(it, ignoreCase = true) }) return null

        if (rules.quietHoursEnabled && rules.onlyUrgentInQuietHours &&
            inQuietHours(now, rules) && !isUrgent(event)
        ) return null

        return event
    }

    private fun acceptPackage(pkg: String, rules: Rules): Boolean =
        if (pkg in Rules.DEFAULT_PACKAGES) {
            // 系统界面、桌面等默认忽略的包永远不转发，切到白名单也不会被意外放行
            false
        } else if (rules.notificationMode == Rules.MODE_WHITELIST) {
            pkg in rules.notificationPackages
        } else {
            pkg !in rules.notificationPackages
        }

    private fun inQuietHours(now: Long, rules: Rules): Boolean {
        val calendar = Calendar.getInstance().apply { timeInMillis = now }
        val minute = calendar.get(Calendar.HOUR_OF_DAY) * 60 + calendar.get(Calendar.MINUTE)
        val start = rules.quietStartMinute
        val end = rules.quietEndMinute
        return if (start <= end) minute in start until end else minute >= start || minute < end
    }

    private fun isUrgent(event: RelayEvent): Boolean =
        event.code != null ||
            event.type == EventType.CALL ||
            event.type == EventType.MISSED_CALL ||
            event.type == EventType.TEST
}

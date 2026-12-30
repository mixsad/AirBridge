package com.airbridge.relay.core

import com.airbridge.relay.data.QuietRepeat
import com.airbridge.relay.data.Rules
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

object RuleEngine {

    /** 返回 null 表示这条事件不需要转发。 */
    fun evaluate(event: RelayEvent, rules: Rules, now: Long = System.currentTimeMillis()): RelayEvent? {
        if (rules.paused) return null
        // 手动测试推送与手动发送的文字是用户主动发出的，不受关键词、包名、免打扰规则影响
        if (event.type == EventType.TEST || event.type == EventType.TEXT) return event
        when (event.type) {
            EventType.SMS -> if (!rules.smsEnabled) return null
            EventType.NOTIFICATION -> if (!rules.notificationEnabled) return null
            EventType.CALL, EventType.MISSED_CALL -> if (!rules.callEnabled) return null
            EventType.TEXT, EventType.TEST -> Unit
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
        val local = LocalDateTime.ofInstant(Instant.ofEpochMilli(now), ZoneId.systemDefault())
        val minute = local.hour * 60 + local.minute
        val start = rules.quietStartMinute
        val end = rules.quietEndMinute
        // 包含开始，不含结束。跨午夜的凌晨部分属于前一天开启的同一段免打扰。
        val date = when {
            start == end -> return false
            start < end -> if (minute in start until end) local.toLocalDate() else return false
            minute >= start -> local.toLocalDate()
            minute < end -> local.toLocalDate().minusDays(1)
            else -> return false
        }
        return when (rules.quietRepeat) {
            QuietRepeat.DAILY -> true
            QuietRepeat.WORKDAYS -> ChinaWorkCalendar.isWorkday(date)
            QuietRepeat.REST_DAYS -> !ChinaWorkCalendar.isWorkday(date)
            QuietRepeat.WEEKDAYS -> date.dayOfWeek.value <= 5
            QuietRepeat.WEEKENDS -> date.dayOfWeek.value >= 6
            QuietRepeat.CUSTOM -> date.dayOfWeek.value in rules.quietWeekdays
        }
    }

    private fun isUrgent(event: RelayEvent): Boolean =
        event.code != null ||
            event.type == EventType.CALL ||
            event.type == EventType.MISSED_CALL ||
            event.type == EventType.TEST
}

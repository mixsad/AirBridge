package com.airbridge.relay.collect

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CallLog
import androidx.core.content.ContextCompat
import com.airbridge.relay.data.CallDetailOptions
import com.airbridge.relay.util.PhoneArea
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 系统通话记录里的一条来电，用来补全来电时间、响铃时长、联系人等信息。 */
data class CallLogEntry(
    val number: String,
    val cachedName: String,
    val date: Long,
    val duration: Int,
    val viaNumber: String,
    val forwarded: Boolean
)

/** 来电通知的详情文案：号码、归属地、来电时间，未接来电再补响铃时长等。 */
object CallDetails {

    private const val TIME_PATTERN = "yyyy-MM-dd HH:mm:ss"

    /**
     * 查询最近一条匹配的系统通话记录。
     *
     * 通话结束瞬间系统可能还没把记录写进 CallLog，调用方需要稍等再查；
     * 没有 READ_CALL_LOG 或查不到时返回 null，由调用方用响铃时间兜底。
     */
    fun latestLog(context: Context, type: Int, number: String?, since: Long): CallLogEntry? {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CALL_LOG
        ) == PackageManager.PERMISSION_GRANTED
        if (!granted) return null

        val cursor = runCatching {
            context.contentResolver.query(
                CallLog.Calls.CONTENT_URI,
                null,
                "${CallLog.Calls.TYPE} = ?",
                arrayOf(type.toString()),
                "${CallLog.Calls.DATE} DESC"
            )
        }.getOrNull() ?: return null

        cursor.use { c ->
            val numberIndex = c.getColumnIndex(CallLog.Calls.NUMBER)
            val nameIndex = c.getColumnIndex(CallLog.Calls.CACHED_NAME)
            val dateIndex = c.getColumnIndex(CallLog.Calls.DATE)
            val durationIndex = c.getColumnIndex(CallLog.Calls.DURATION)
            val viaIndex = c.getColumnIndex("via_number")
            val forwardColumns = c.columnNames.filter { it.contains("forward", ignoreCase = true) }

            var checked = 0
            while (c.moveToNext() && checked < 30) {
                checked++
                val date = if (dateIndex >= 0) c.getLong(dateIndex) else 0L
                if (date > 0L && date < since - 300_000L) break
                val entryNumber = if (numberIndex >= 0) c.getString(numberIndex).orEmpty() else ""
                if (!sameNumber(number, entryNumber)) continue
                val forwarded = forwardColumns.any { column ->
                    val index = c.getColumnIndex(column)
                    index >= 0 && c.getInt(index) == 1
                }
                return CallLogEntry(
                    number = entryNumber,
                    cachedName = if (nameIndex >= 0) c.getString(nameIndex).orEmpty() else "",
                    date = date,
                    duration = if (durationIndex >= 0) c.getInt(durationIndex) else 0,
                    viaNumber = if (viaIndex >= 0) c.getString(viaIndex).orEmpty() else "",
                    forwarded = forwarded
                )
            }
        }
        return null
    }

    /**
     * 组装来电详情的正文。
     *
     * @param missed 是否是未接来电（未接时会补上响铃时长）
     * @param log 通话结束后的系统通话记录，可为空
     * @param ringSeconds 系统通话记录不可用时，用响铃起止时间估算的秒数
     */
    fun incomingBody(
        context: Context,
        number: String?,
        timeMillis: Long,
        missed: Boolean,
        log: CallLogEntry? = null,
        ringSeconds: Int = 0,
        options: CallDetailOptions = CallDetailOptions()
    ): String {
        val displayNumber = number?.trim().takeUnless { it.isNullOrBlank() }
            ?: log?.number?.trim().takeUnless { it.isNullOrBlank() }
            ?: "未知号码"

        val lines = ArrayList<String>(7)
        lines += displayNumber

        if (options.showArea) {
            val area = PhoneArea.lookup(context, displayNumber)
            if (!area.isNullOrBlank()) {
                lines += area
            } else if (PhoneArea.looksLikeMobile(displayNumber)) {
                lines += "归属地：未知"
            }
        }

        if (missed && options.showRingDuration) {
            val duration = log?.duration?.takeIf { it > 0 } ?: ringSeconds.takeIf { it > 0 }
            lines += if (duration != null) "响了 ${duration} 秒，没接到" else "响铃后没接到"
        }

        if (options.showTime) {
            lines += "来电时间：" + SimpleDateFormat(TIME_PATTERN, Locale.getDefault()).format(Date(timeMillis))
        }

        if (options.showContact) {
            log?.cachedName?.trim()?.takeIf { it.isNotEmpty() }?.let { lines += "联系人：$it" }
        }
        if (options.showViaNumber) {
            log?.viaNumber?.trim()?.takeIf { it.isNotEmpty() }?.let { lines += "被呼号码：$it" }
        }
        if (options.showForwarded && log?.forwarded == true) lines += "呼叫转移：是"

        return lines.joinToString("\n")
    }

    private fun digits(value: String?): String {
        var digits = value.orEmpty().filter(Char::isDigit)
        if (digits.startsWith("0086")) {
            digits = digits.substring(4)
        } else if (digits.startsWith("86") && digits.length >= 13) {
            digits = digits.substring(2)
        }
        return digits
    }

    private fun sameNumber(expected: String?, actual: String): Boolean {
        val a = digits(expected)
        // 来电号码未知时，只按类型和时间范围匹配最近一条
        if (a.isEmpty()) return true
        val b = digits(actual)
        if (b.isEmpty()) return false
        if (a == b) return true
        return a.length >= 7 && b.length >= 7 && (a.endsWith(b) || b.endsWith(a))
    }
}

package com.airbridge.relay.update

import android.content.Context
import java.time.LocalDate

/** 记录每日自动检查更新的日期，以及需要强制更新的红标版本。 */
internal class UpdateGuardStore(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences("airbridge_update_guard", Context.MODE_PRIVATE)

    fun lastCheckDate(): String = prefs.getString(KEY_LAST_DATE, "").orEmpty()

    fun isDailyCheckDue(): Boolean = lastCheckDate() != LocalDate.now().toString()

    fun markCheckedToday() {
        prefs.edit().putString(KEY_LAST_DATE, LocalDate.now().toString()).apply()
    }

    fun isHeartbeatDue(): Boolean = prefs.getString(KEY_HEARTBEAT_DATE, "").orEmpty() != LocalDate.now().toString()

    fun markHeartbeatToday() {
        prefs.edit().putString(KEY_HEARTBEAT_DATE, LocalDate.now().toString()).apply()
    }

    fun criticalRelease(): ReleaseInfo? {
        val version = prefs.getString(KEY_CRITICAL_VERSION, "").orEmpty()
        if (version.isBlank()) return null
        return ReleaseInfo(
            version = version,
            name = prefs.getString(KEY_CRITICAL_NAME, "").orEmpty().ifBlank { "AirBridge $version" },
            notes = prefs.getString(KEY_CRITICAL_NOTES, "").orEmpty(),
            critical = true
        )
    }

    fun saveCritical(release: ReleaseInfo) {
        prefs.edit()
            .putString(KEY_CRITICAL_VERSION, release.version)
            .putString(KEY_CRITICAL_NAME, release.name)
            .putString(KEY_CRITICAL_NOTES, release.notes)
            .apply()
    }

    fun clearCritical() {
        prefs.edit()
            .remove(KEY_CRITICAL_VERSION)
            .remove(KEY_CRITICAL_NAME)
            .remove(KEY_CRITICAL_NOTES)
            .apply()
    }

    private companion object {
        const val KEY_LAST_DATE = "last_check_date"
        const val KEY_HEARTBEAT_DATE = "heartbeat_date"
        const val KEY_CRITICAL_VERSION = "critical_version"
        const val KEY_CRITICAL_NAME = "critical_name"
        const val KEY_CRITICAL_NOTES = "critical_notes"
    }
}

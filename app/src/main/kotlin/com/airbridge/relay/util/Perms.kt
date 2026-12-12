package com.airbridge.relay.util

import android.Manifest
import android.app.ActivityManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.airbridge.relay.service.RelayService

object Perms {

    data class Snapshot(
        val sms: Boolean,
        val phone: Boolean,
        val callLog: Boolean,
        val callPhone: Boolean,
        val postNotifications: Boolean,
        val notificationListener: Boolean,
        val ignoreBatteryOptimizations: Boolean,
        val serviceRunning: Boolean
    )

    private val AUTO_START_ACTIVITIES = listOf(
        "com.miui.securitycenter" to "com.miui.permcenter.autostart.AutoStartManagementActivity",
        "com.hihonor.systemmanager" to "com.hihonor.systemmanager.startupmgr.ui.StartupNormalAppListActivity",
        "com.huawei.systemmanager" to "com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity",
        "com.coloros.safecenter" to "com.coloros.safecenter.startupapp.StartupAppListActivity",
        "com.vivo.permissionmanager" to "com.vivo.permissionmanager.activity.BgStartUpManagerActivity"
    )

    fun snapshot(context: Context): Snapshot = Snapshot(
        sms = granted(context, Manifest.permission.RECEIVE_SMS),
        phone = granted(context, Manifest.permission.READ_PHONE_STATE),
        callLog = granted(context, Manifest.permission.READ_CALL_LOG),
        callPhone = granted(context, Manifest.permission.CALL_PHONE),
        postNotifications = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            granted(context, Manifest.permission.POST_NOTIFICATIONS),
        notificationListener = NotificationManagerCompat.getEnabledListenerPackages(context)
            .contains(context.packageName),
        ignoreBatteryOptimizations = ignoringBatteryOptimizations(context),
        serviceRunning = serviceRunning(context)
    )

    fun openNotificationListenerSettings(context: Context): Boolean =
        open(context, Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))

    fun openBatteryOptimizationSettings(context: Context): Boolean =
        open(context, Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))

    /** 直接弹系统的"允许忽略电池优化"对话框；ROM 不支持时退回电池优化列表页。 */
    fun requestIgnoreBatteryOptimizations(context: Context): Boolean {
        if (ignoringBatteryOptimizations(context)) return true
        val direct = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS)
            .setData(Uri.parse("package:${context.packageName}"))
        if (open(context, direct)) return true
        return openBatteryOptimizationSettings(context)
    }

    fun openAppDetails(context: Context): Boolean = open(
        context,
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))
    )

    /** 跳到厂商的启动管理页；找不到就退回应用详情页。 */
    fun openAutoStart(context: Context): Boolean {
        for ((pkg, cls) in AUTO_START_ACTIVITIES) {
            val intent = Intent().setComponent(ComponentName(pkg, cls))
            if (open(context, intent)) return true
        }
        return openAppDetails(context)
    }

    private fun granted(context: Context, permission: String): Boolean =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    private fun ignoringBatteryOptimizations(context: Context): Boolean =
        context.getSystemService(PowerManager::class.java)
            ?.isIgnoringBatteryOptimizations(context.packageName) == true

    private fun serviceRunning(context: Context): Boolean =
        context.getSystemService(ActivityManager::class.java)
            ?.getRunningServices(Int.MAX_VALUE)
            ?.any { it.service.className == RelayService::class.java.name } == true

    private fun open(context: Context, intent: Intent): Boolean = runCatching {
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    }.getOrDefault(false)
}

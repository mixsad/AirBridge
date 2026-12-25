package com.airbridge.relay.util

import android.Manifest
import android.app.ActivityManager
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.airbridge.relay.AirBridgeApp
import com.airbridge.relay.service.RelayService

object Perms {

    data class Snapshot(
        val sms: Boolean,
        val phone: Boolean,
        val callLog: Boolean,
        val callPhone: Boolean,
        val postNotifications: Boolean,
        val notificationsEnabled: Boolean,
        val inboxChannelEnabled: Boolean,
        val inboxChannelHigh: Boolean,
        val notificationsAlerting: Boolean,
        val backgroundRestricted: Boolean,
        val backgroundDataRestricted: Boolean,
        val powerSaveMode: Boolean,
        val notificationListener: Boolean,
        val ignoreBatteryOptimizations: Boolean,
        val serviceRunning: Boolean
    )

    private val AUTO_START_ACTIVITIES = listOf(
        "com.miui.securitycenter" to "com.miui.permcenter.autostart.AutoStartManagementActivity",
        "com.hihonor.systemmanager" to "com.hihonor.systemmanager.startupmgr.ui.StartupNormalAppListActivity",
        "com.huawei.systemmanager" to "com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity",
        "com.huawei.systemmanager" to "com.huawei.systemmanager.optimize.process.ProtectActivity",
        "com.coloros.safecenter" to "com.coloros.safecenter.permission.startup.StartupAppListActivity",
        "com.coloros.safecenter" to "com.coloros.safecenter.startupapp.StartupAppListActivity",
        "com.oppo.safe" to "com.oppo.safe.permission.startup.StartupAppListActivity",
        "com.vivo.permissionmanager" to "com.vivo.permissionmanager.activity.BgStartUpManagerActivity",
        "com.iqoo.secure" to "com.iqoo.secure.ui.phoneoptimize.BgStartUpManager",
        "com.iqoo.secure" to "com.iqoo.secure.ui.phoneoptimize.AddWhiteListActivity"
    )

    fun snapshot(context: Context): Snapshot {
        val manager = context.getSystemService(NotificationManager::class.java)
        val inboxChannel = manager?.getNotificationChannel(AirBridgeApp.CHANNEL_INBOX)
        val activityManager = context.getSystemService(ActivityManager::class.java)
        val backgroundRestricted = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P &&
            activityManager?.isBackgroundRestricted == true
        val connectivity = context.getSystemService(ConnectivityManager::class.java)
        val dataRestricted = connectivity?.restrictBackgroundStatus ==
            ConnectivityManager.RESTRICT_BACKGROUND_STATUS_ENABLED
        val powerSaveMode = context.getSystemService(PowerManager::class.java)?.isPowerSaveMode == true
        return Snapshot(
            sms = granted(context, Manifest.permission.RECEIVE_SMS),
            phone = granted(context, Manifest.permission.READ_PHONE_STATE),
            callLog = granted(context, Manifest.permission.READ_CALL_LOG),
            callPhone = granted(context, Manifest.permission.CALL_PHONE),
            postNotifications = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                granted(context, Manifest.permission.POST_NOTIFICATIONS),
            notificationsEnabled = NotificationManagerCompat.from(context).areNotificationsEnabled(),
            inboxChannelEnabled = inboxChannel == null ||
                inboxChannel.importance != NotificationManager.IMPORTANCE_NONE,
            inboxChannelHigh = inboxChannel == null ||
                inboxChannel.importance >= NotificationManager.IMPORTANCE_HIGH,
            notificationsAlerting = inboxChannel == null ||
                inboxChannel.sound != null || inboxChannel.shouldVibrate(),
            backgroundRestricted = backgroundRestricted,
            backgroundDataRestricted = dataRestricted,
            powerSaveMode = powerSaveMode,
            notificationListener = NotificationManagerCompat.getEnabledListenerPackages(context)
                .contains(context.packageName),
            ignoreBatteryOptimizations = ignoringBatteryOptimizations(context),
            serviceRunning = RelayService.isRunning()
        )
    }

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

    /** 打开本应用的通知设置页，方便开启横幅 / 锁屏通知或恢复被关闭的接收消息类别。 */
    fun openAppNotificationSettings(context: Context): Boolean {
        val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        if (open(context, intent)) return true
        return openAppDetails(context)
    }

    /** 打开系统 WLAN 设置，方便打开锁屏保持 WLAN 连接；不支持时退回应用详情。 */
    fun openWifiSettings(context: Context): Boolean {
        if (open(context, Intent(Settings.ACTION_WIFI_SETTINGS))) return true
        return openAppDetails(context)
    }

    /** 打开系统电池设置页，方便关省电模式、找「更多电池设置」；不支持时退回应用详情。 */
    fun openBatterySettings(context: Context): Boolean {
        val candidates = listOf(
            ComponentName(
                "com.huawei.systemmanager",
                "com.huawei.systemmanager.power.ui.PowerSettingsActivity"
            ),
            ComponentName(
                "com.samsung.android.lool",
                "com.samsung.android.sm.ui.battery.BatteryActivity"
            ),
            ComponentName(
                "com.samsung.android.sm_cn",
                "com.samsung.android.sm.ui.battery.BatteryActivity"
            )
        )
        for (component in candidates) {
            if (open(context, Intent().setComponent(component))) return true
        }
        if (open(context, Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS))) return true
        return openAppDetails(context)
    }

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

    private fun open(context: Context, intent: Intent): Boolean = runCatching {
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    }.getOrDefault(false)
}

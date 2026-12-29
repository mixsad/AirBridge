package com.airbridge.relay

import android.app.Application
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.media.AudioAttributes
import android.os.Build
import android.provider.Settings
import com.airbridge.relay.core.AppGraph
import com.airbridge.relay.i18n.AppLanguage
import com.airbridge.relay.quick.QuickControlCenter
import com.airbridge.relay.receive.NtfyReceiver
import com.airbridge.relay.transfer.LanNetwork
import com.airbridge.relay.work.FlushScheduler
import kotlinx.coroutines.launch

class AirBridgeApp : Application() {

    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(AppLanguage.wrap(base))
    }

    override fun onCreate() {
        super.onCreate()
        AppGraph.init(this)
        LanNetwork.init(this)
        com.airbridge.relay.transfer.QuickDrop.init(this)
        AppLanguage.init(this, AppGraph.settings.language)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) createChannels()
        FlushScheduler.periodic(this)

        // 设置或接收连接状态变化时，同步刷新桌面小组件与快捷设置磁贴。
        AppGraph.scope.launch {
            AppGraph.settings.revision.collect { QuickControlCenter.refreshAll(this@AirBridgeApp) }
        }
        AppGraph.scope.launch {
            NtfyReceiver.state.collect { QuickControlCenter.refreshAll(this@AirBridgeApp) }
        }
    }

    @androidx.annotation.RequiresApi(Build.VERSION_CODES.O)
    private fun createChannels() {
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_STATUS,
                getString(R.string.channel_status),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.channel_status_desc)
                setShowBadge(false)
            }
        )

        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ALERT,
                "发送失败提醒",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "消息发不出去时提醒你检查后台放行"
            }
        )

        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_INBOX,
                getString(R.string.channel_inbox),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = getString(R.string.channel_inbox_desc)
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 250, 180, 250)
                setSound(
                    Settings.System.DEFAULT_NOTIFICATION_URI,
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                setShowBadge(true)
            }
        )
    }

    companion object {
        const val CHANNEL_STATUS = "relay_status"
        const val CHANNEL_ALERT = "relay_alert"
        const val CHANNEL_INBOX = "relay_inbox"
    }
}

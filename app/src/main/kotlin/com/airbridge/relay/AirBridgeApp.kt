package com.airbridge.relay

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import com.airbridge.relay.core.AppGraph
import com.airbridge.relay.i18n.AppLanguage
import com.airbridge.relay.transfer.LanNetwork
import com.airbridge.relay.work.FlushScheduler

class AirBridgeApp : Application() {

    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(AppLanguage.wrap(base))
    }

    override fun onCreate() {
        super.onCreate()
        AppGraph.init(this)
        LanNetwork.init(this)
        AppLanguage.init(this, AppGraph.settings.language)

        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(
                CHANNEL_STATUS,
                getString(R.string.channel_status),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.channel_status_desc)
                setShowBadge(false)
            }
        )

        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(
                CHANNEL_ALERT,
                "发送失败提醒",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "消息发不出去时提醒你检查后台放行"
            }
        )

        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(
                CHANNEL_INBOX,
                getString(R.string.channel_inbox),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = getString(R.string.channel_inbox_desc)
                enableVibration(true)
                setShowBadge(true)
            }
        )

        FlushScheduler.periodic(this)
    }

    companion object {
        const val CHANNEL_STATUS = "relay_status"
        const val CHANNEL_ALERT = "relay_alert"
        const val CHANNEL_INBOX = "relay_inbox"
    }
}

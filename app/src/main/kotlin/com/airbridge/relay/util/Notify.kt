package com.airbridge.relay.util

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.airbridge.relay.AirBridgeApp
import com.airbridge.relay.MainActivity
import com.airbridge.relay.R

/** 消息发不出去时在手机上提醒，避免"悄无声息地不转发"。 */
object Notify {

    private const val ID_STUCK = 1002

    fun stuck(context: Context, pending: Int, error: String?) {
        val open = PendingIntent.getActivity(
            context,
            1,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val detail = buildString {
            append("锁屏后系统会掐掉后台网络。请到「状态」页把电池优化放行，并允许自启动。")
            if (!error.isNullOrBlank()) {
                append("\n\n最近一次错误：")
                append(error.take(160))
            }
        }
        val notification = NotificationCompat.Builder(context, AirBridgeApp.CHANNEL_ALERT)
            .setSmallIcon(R.drawable.ic_stat_relay)
            .setContentTitle("有 $pending 条消息没发出去")
            .setContentText("点开看怎么放行")
            .setStyle(NotificationCompat.BigTextStyle().bigText(detail))
            .setContentIntent(open)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .build()
        runCatching { NotificationManagerCompat.from(context).notify(ID_STUCK, notification) }
    }

    fun clear(context: Context) {
        runCatching { NotificationManagerCompat.from(context).cancel(ID_STUCK) }
    }
}

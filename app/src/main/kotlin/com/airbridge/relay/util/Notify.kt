package com.airbridge.relay.util

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.airbridge.relay.AirBridgeApp
import com.airbridge.relay.MainActivity
import com.airbridge.relay.R
import com.airbridge.relay.core.EventType
import com.airbridge.relay.receive.CopyCodeReceiver

/** 消息发不出去时在手机上提醒，避免"悄无声息地不转发"；接收端收到消息时也走这里。 */
object Notify {

    /** 点接收端通知时带上的消息 id，MainActivity 据此打开对应详情。 */
    const val EXTRA_RECEIVED_ID = "com.airbridge.relay.extra.RECEIVED_ID"

    private const val ID_STUCK = 1002
    private const val ID_TRANSFER = 1003
    private const val ID_INBOX_BASE = 10_000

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

    /**
     * 接收端收到一条消息：弹本地通知（高优先级，锁屏也会亮屏提示）。
     * 识别出验证码时附带「复制验证码」按钮。
     */
    fun received(
        context: Context,
        id: Long,
        type: EventType,
        title: String,
        body: String,
        code: String?,
        imagePath: String? = null,
        imageAnimated: Boolean = false
    ) {
        val notificationId = ID_INBOX_BASE + id.toInt()
        val open = PendingIntent.getActivity(
            context,
            notificationId,
            Intent(context, MainActivity::class.java)
                .putExtra(EXTRA_RECEIVED_ID, id)
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val category = when (type) {
            EventType.CALL, EventType.MISSED_CALL -> NotificationCompat.CATEGORY_CALL
            EventType.SMS -> NotificationCompat.CATEGORY_MESSAGE
            else -> NotificationCompat.CATEGORY_MESSAGE
        }

        val bigPicture = imagePath?.takeIf { it.isNotBlank() }
            ?.let { ImageStore.decodeForNotification(it, 1080) }
        val displayBody = body.ifBlank { if (bigPicture != null) "收到一张图片" else "" }

        val builder = NotificationCompat.Builder(context, AirBridgeApp.CHANNEL_INBOX)
            .setSmallIcon(R.drawable.ic_stat_relay)
            .setContentTitle(title)
            .setContentText(displayBody)
            .setCategory(category)
            // 最高优先级 + 默认响铃/震动/呼吸灯 + 锁屏可见，尽量让系统弹横幅
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setAutoCancel(true)
            .setWhen(System.currentTimeMillis())
            .setContentIntent(open)

        if (bigPicture != null) {
            val thumb = imagePath?.let { ImageStore.decodeForNotification(it, 220) }
            if (thumb != null) builder.setLargeIcon(thumb)
            builder.setStyle(
                NotificationCompat.BigPictureStyle()
                    .bigPicture(bigPicture)
                    .bigLargeIcon(null as android.graphics.Bitmap?)
            )
        } else {
            builder.setStyle(NotificationCompat.BigTextStyle().bigText(displayBody))
        }

        code?.let { value ->
            val copy = PendingIntent.getBroadcast(
                context,
                notificationId,
                Intent(context, CopyCodeReceiver::class.java)
                    .putExtra(CopyCodeReceiver.EXTRA_CODE, value)
                    .putExtra(CopyCodeReceiver.EXTRA_NOTIFICATION_ID, notificationId),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(0, "复制验证码", copy)
        }

        // Android 13+ 没给通知权限时这里会静默失败，页面里会提示去授权
        runCatching { NotificationManagerCompat.from(context).notify(notificationId, builder.build()) }
    }

    /** 局域网收到文件时提醒用户保存位置。 */
    fun transferReceived(context: Context, name: String, path: String) {
        val open = PendingIntent.getActivity(
            context,
            3,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, AirBridgeApp.CHANNEL_ALERT)
            .setSmallIcon(R.drawable.ic_stat_relay)
            .setContentTitle("已收到文件")
            .setContentText("$name 已保存到 $path")
            .setStyle(NotificationCompat.BigTextStyle().bigText("$name\n已保存到 $path"))
            .setContentIntent(open)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .build()
        runCatching { NotificationManagerCompat.from(context).notify(ID_TRANSFER, notification) }
    }

    fun clear(context: Context) {
        runCatching { NotificationManagerCompat.from(context).cancel(ID_STUCK) }
    }
}

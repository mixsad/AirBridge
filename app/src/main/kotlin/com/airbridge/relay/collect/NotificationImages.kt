package com.airbridge.relay.collect

import android.app.Notification
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import com.airbridge.relay.core.EventImage
import com.airbridge.relay.util.ImageStore

/**
 * 从通知里提取图片或动图。
 *
 * 优先顺序：
 * 1. 会话样式（MessagingStyle）最新一条消息里的图片/URI，URI 可能是 GIF，能保留动画；
 * 2. BigPictureStyle 或标准扩展字段里的图片；
 * 3. 自定义通知布局（RemoteViews）里的大尺寸 ImageView。
 */
object NotificationImages {

    fun extract(context: Context, notification: Notification, extras: Bundle?): EventImage? {
        // 音乐/媒体播放通知里的封面不是消息图片，避免切歌时被当成图片转发
        if (notification.category == Notification.CATEGORY_TRANSPORT) return null
        if (extras?.containsKey(Notification.EXTRA_MEDIA_SESSION) == true) return null
        messaging(context, extras)?.let { return it }
        picture(context, extras)?.let { return it }
        remoteViews(context, notification)?.let { return it }
        return null
    }

    /** 会话通知最新一条消息里的图片，URI 方式可以保留 GIF 原始字节。 */
    private fun messaging(context: Context, extras: Bundle?): EventImage? {
        val raw = extras?.getParcelableArray(Notification.EXTRA_MESSAGES) ?: return null
        val last = raw.lastOrNull() as? Bundle ?: return null
        var bitmap: Bitmap? = null
        var uri: Uri? = null
        var uriMime: String? = null
        for (key in last.keySet()) {
            val value = runCatching { last.get(key) }.getOrNull() ?: continue
            when (value) {
                is Bitmap -> if (bitmap == null) bitmap = value
                is Icon -> if (bitmap == null) bitmap = iconToBitmap(context, value)
                is Uri -> if (uri == null) uri = value
                is String -> when {
                    value.startsWith("image/") -> uriMime = value
                    key.contains("uri", ignoreCase = true) &&
                        (value.startsWith("content://") || value.startsWith("file://")) -> uri = Uri.parse(value)
                }
            }
        }
        uri?.let { ImageStore.saveUri(context, it, uriMime) }?.let { return it }
        bitmap?.takeIf { it.width >= MIN_SIDE && it.height >= MIN_SIDE }
            ?.let { ImageStore.saveBitmap(context, it) }
            ?.let { return it }
        return null
    }

    /** BigPictureStyle 与标准图片扩展字段。 */
    private fun picture(context: Context, extras: Bundle?): EventImage? {
        if (extras == null) return null
        val keys = LinkedHashSet<String>()
        keys.add(Notification.EXTRA_PICTURE)
        keys.add("android.bigPicture")
        for (key in extras.keySet()) {
            val lower = key.lowercase()
            if (lower.contains("picture") && !lower.contains("description")) keys.add(key)
        }
        for (key in keys) {
            val value = runCatching { extras.get(key) }.getOrNull() ?: continue
            val bitmap = when (value) {
                is Bitmap -> value
                is Icon -> iconToBitmap(context, value)
                else -> null
            } ?: continue
            if (bitmap.width >= MIN_SIDE && bitmap.height >= MIN_SIDE) {
                return ImageStore.saveBitmap(context, bitmap)
            }
        }
        return null
    }

    /** 自定义通知布局里的大图，过滤掉小图标和头像。 */
    private fun remoteViews(context: Context, notification: Notification): EventImage? {
        val minPx = (88 * context.resources.displayMetrics.density).toInt().coerceAtLeast(160)
        var best: Bitmap? = null
        listOf(notification.contentView, notification.bigContentView, notification.headsUpContentView).forEach { views ->
            if (views == null) return@forEach
            runCatching {
                val root = views.apply(context, FrameLayout(context))
                val found = findLargeImage(root, minPx)
                if (found != null && (best == null || area(found) > area(best!!))) best = found
            }
        }
        return best?.let { ImageStore.saveBitmap(context, it) }
    }

    private fun findLargeImage(view: View?, minPx: Int): Bitmap? {
        if (view == null) return null
        var result: Bitmap? = null
        if (view is ImageView) {
            val drawable = view.drawable
            val width = drawable?.intrinsicWidth ?: 0
            val height = drawable?.intrinsicHeight ?: 0
            if (width >= minPx && height >= minPx) {
                result = drawableToBitmap(drawable)
            }
        }
        if (view is ViewGroup) {
            for (index in 0 until view.childCount) {
                val child = findLargeImage(view.getChildAt(index), minPx) ?: continue
                if (result == null || area(child) > area(result)) result = child
            }
        }
        return result
    }

    private fun iconToBitmap(context: Context, icon: Icon): Bitmap? =
        runCatching { drawableToBitmap(icon.loadDrawable(context)) }.getOrNull()

    private fun drawableToBitmap(drawable: Drawable?): Bitmap? {
        if (drawable == null) return null
        if (drawable is BitmapDrawable) return drawable.bitmap
        val width = drawable.intrinsicWidth
        val height = drawable.intrinsicHeight
        if (width <= 0 || height <= 0) return null
        return runCatching {
            val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            drawable.setBounds(0, 0, width, height)
            drawable.draw(canvas)
            bitmap
        }.getOrNull()
    }

    private fun area(bitmap: Bitmap): Long = bitmap.width.toLong() * bitmap.height.toLong()

    private const val MIN_SIDE = 64
}

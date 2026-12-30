package com.airbridge.relay.util

import android.app.Notification
import android.app.NotificationManager
import android.app.Service
import android.os.Build
import android.os.Handler
import android.os.Looper
import com.airbridge.relay.core.AppGraph

/**
 * 前台服务通知的统一发布入口。
 *
 * Android 13 开始用户可以滑掉前台服务的常驻通知，而服务继续在前台运行；但系统不允许应用
 * 直接撤下前台服务通知。开启「隐藏前台通知」后：
 * - 通知不再标记为常驻（setOngoing(false)），用户横滑即可撤下，状态栏图标也随之消失；
 * - 撤下后服务状态变化不再重新弹出通知（只在开关刚打开时刷新一次）；
 * - 启动前台服务后仍尽力尝试撤下一次，个别系统版本支持时可直接隐藏。
 * Android 12 及以下系统不允许隐藏前台服务通知，仍保持常驻显示。
 */
object ForegroundNotifications {

    private const val DISMISS_DELAY_MILLIS = 250L
    private val lastHidden = HashMap<Int, Boolean>()

    fun hideEnabled(): Boolean =
        runCatching { AppGraph.settings.hideForegroundNotification }.getOrDefault(false)

    /** 当前系统是否走隐藏逻辑（Android 13 及以上且开启开关）。 */
    fun hidden(): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && hideEnabled()

    /** 前台服务首次 startForeground 之后调用。 */
    fun afterStart(service: Service, id: Int) {
        val hidden = hidden()
        synchronized(lastHidden) { lastHidden[id] = hidden }
        if (hidden) dismissEventually(service, id)
    }

    /**
     * 通知内容或设置变化时调用。
     * 隐藏模式下只在刚开启开关时刷新一次（让通知变成可滑掉的样式），之后不再重新弹出。
     */
    fun refresh(service: Service, id: Int, notification: Notification) {
        val hidden = hidden()
        val wasHidden = synchronized(lastHidden) { lastHidden[id] ?: false }
        if (hidden && wasHidden) return
        val manager = service.getSystemService(NotificationManager::class.java) ?: return
        runCatching { manager.notify(id, notification) }
        synchronized(lastHidden) { lastHidden[id] = hidden }
        if (hidden) dismissEventually(service, id)
    }

    /** 通知被系统撤下（滑掉）后，下一次状态变化时无需再处理。 */
    private fun dismissEventually(service: Service, id: Int) {
        Handler(Looper.getMainLooper()).postDelayed({
            if (!hidden()) return@postDelayed
            val manager = service.getSystemService(NotificationManager::class.java) ?: return@postDelayed
            runCatching { manager.cancel(id) }
        }, DISMISS_DELAY_MILLIS)
    }
}

package com.airbridge.relay.util

import android.app.ActivityManager
import android.content.Context

/**
 * 最近任务列表里的 AirBridge 卡片显隐。
 *
 * 用当前任务自己的 setExcludeFromRecents 开关，不修改 Activity 生命周期；
 * 个别 ROM 上失败时保持系统默认行为，不影响前台服务。
 */
object Recents {
    fun apply(context: Context, hide: Boolean) {
        runCatching {
            val manager = context.getSystemService(ActivityManager::class.java) ?: return
            manager.appTasks.firstOrNull()?.setExcludeFromRecents(hide)
        }
    }
}

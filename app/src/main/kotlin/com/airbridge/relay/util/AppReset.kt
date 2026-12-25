package com.airbridge.relay.util

import android.app.ActivityManager
import android.content.Context
import android.os.Process
import androidx.work.WorkManager
import com.airbridge.relay.service.RelayService

/**
 * 一键恢复初始状态。
 *
 * 调用系统的 clearApplicationUserData()，等价于用户在系统设置里「清除数据」：
 * 清空全部私有数据、通知与 URI 授权，并撤销所有运行时权限；随后进程会被结束，
 * 用户重新打开 App 时就是全新的首次引导。
 */
object AppReset {

    fun clearAll(context: Context): Boolean {
        val app = context.applicationContext
        // 先停掉常驻服务和定时任务，避免清理过程中还往数据库或网络写入
        runCatching { RelayService.stop(app) }
        runCatching { WorkManager.getInstance(app).cancelAllWork() }
        val activityManager = app.getSystemService(ActivityManager::class.java) ?: return false
        val cleared = runCatching { activityManager.clearApplicationUserData() }.getOrDefault(false)
        if (cleared) {
            // 部分 ROM 清除后不会立刻杀掉进程，这里主动退出，保证下次打开是全新引导
            runCatching { Process.killProcess(Process.myPid()) }
        }
        return cleared
    }
}

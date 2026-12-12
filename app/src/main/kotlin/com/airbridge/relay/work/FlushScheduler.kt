package com.airbridge.relay.work

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import java.util.concurrent.TimeUnit

object FlushScheduler {

    private const val UNIQUE_ONCE = "airbridge_flush_once"
    private const val UNIQUE_PERIODIC = "airbridge_flush_periodic"
    private const val UNIQUE_CALL_FORWARD = "airbridge_call_forward"

    private val networkConstraint = Constraints.Builder()
        .setRequiredNetworkType(NetworkType.CONNECTED)
        .build()

    /** 每条消息入队后都挂一个一次性任务，进程内立即发送失败时由它补发。 */
    fun backup(context: Context) {
        val request = OneTimeWorkRequestBuilder<SendWorker>()
            .setConstraints(networkConstraint)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .build()
        WorkManager.getInstance(context)
            .enqueueUniqueWork(UNIQUE_ONCE, ExistingWorkPolicy.KEEP, request)
    }

    /** 周期兜底：补发积压消息 + 按时间表开关呼叫转移。 */
    fun periodic(context: Context) {
        val flush = PeriodicWorkRequestBuilder<SendWorker>(15, TimeUnit.MINUTES)
            .setConstraints(networkConstraint)
            .build()
        WorkManager.getInstance(context)
            .enqueueUniquePeriodicWork(UNIQUE_PERIODIC, ExistingPeriodicWorkPolicy.KEEP, flush)

        val forward = PeriodicWorkRequestBuilder<CallForwardWorker>(15, TimeUnit.MINUTES).build()
        WorkManager.getInstance(context)
            .enqueueUniquePeriodicWork(UNIQUE_CALL_FORWARD, ExistingPeriodicWorkPolicy.KEEP, forward)
    }
}

package com.airbridge.relay.work

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.airbridge.relay.core.MessageQueue

/** 兜底重试：进程被杀或当时没网时，由 WorkManager 补发。 */
class SendWorker(appContext: Context, params: WorkerParameters) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result =
        if (MessageQueue.flush(applicationContext)) Result.success() else Result.retry()
}

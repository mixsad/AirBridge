package com.airbridge.relay.work

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.airbridge.relay.core.AppGraph
import com.airbridge.relay.service.RelayService
import com.airbridge.relay.telephony.CallForwardingManager
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Calendar
import kotlin.coroutines.resume

/** 按时间表自动开通 / 取消呼叫转移。后台不能拉起拨号盘，所以只走 USSD 接口。 */
class CallForwardWorker(appContext: Context, params: WorkerParameters) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        RelayService.ensureRunning(applicationContext)
        val settings = AppGraph.settings
        val config = settings.callForward
        if (!config.scheduleEnabled || config.targetNumber.isBlank()) return Result.success()

        val target = CallForwardingManager.normalizeNumber(config.targetNumber)
        if (target.isEmpty()) {
            settings.updateCallForward { it.copy(lastMessage = "呼叫转移号码格式不正确，请重新填写") }
            return Result.success()
        }

        val desired = shouldForwardNow(config.scheduleOnMinute, config.scheduleOffMinute)
        if (desired == settings.callForwardActive) return Result.success()

        // 关闭时要把四种类型全部取消，只关一种会留下其它类型的转移
        val outcome = if (desired) {
            val mmi = CallForwardingManager.mmi(
                CallForwardingManager.Action.ACTIVATE,
                config.mode,
                target
            )
            withTimeoutOrNull(USSD_TIMEOUT_MILLIS) { execute(config.simSlot, mmi) }
        } else {
            withTimeoutOrNull(CANCEL_ALL_TIMEOUT_MILLIS) { cancelAll(config.simSlot) }
        } ?: return Result.retry()
        if (outcome.failed) return Result.retry()

        settings.setCallForwardActive(desired)
        settings.updateCallForward {
            it.copy(lastMessage = if (desired) "定时任务：已开通呼叫转移" else "定时任务：已取消呼叫转移")
        }
        return Result.success()
    }

    private suspend fun execute(subId: Int, mmi: String): CallForwardingManager.Outcome =
        suspendCancellableCoroutine { continuation ->
            CallForwardingManager.execute(applicationContext, subId, mmi, allowDialerFallback = false) { outcome ->
                if (continuation.isActive) continuation.resume(outcome)
            }
        }

    private suspend fun cancelAll(subId: Int): CallForwardingManager.Outcome =
        suspendCancellableCoroutine { continuation ->
            CallForwardingManager.cancelAll(applicationContext, subId) { outcome ->
                if (continuation.isActive) continuation.resume(outcome)
            }
        }

    private fun shouldForwardNow(onMinute: Int, offMinute: Int): Boolean {
        val calendar = Calendar.getInstance()
        val minute = calendar.get(Calendar.HOUR_OF_DAY) * 60 + calendar.get(Calendar.MINUTE)
        return if (onMinute <= offMinute) minute in onMinute until offMinute
        else minute >= onMinute || minute < offMinute
    }

    private companion object {
        const val USSD_TIMEOUT_MILLIS = 20_000L
        const val CANCEL_ALL_TIMEOUT_MILLIS = 60_000L
    }
}

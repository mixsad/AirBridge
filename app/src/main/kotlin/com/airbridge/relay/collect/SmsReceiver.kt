package com.airbridge.relay.collect

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.PowerManager
import android.provider.Telephony
import androidx.core.content.getSystemService
import com.airbridge.relay.core.AppGraph
import com.airbridge.relay.core.EventType
import com.airbridge.relay.core.Relay
import com.airbridge.relay.core.RelayEvent
import com.airbridge.relay.core.VerificationCode
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** 接收系统短信广播（不需要成为默认短信应用）。 */
class SmsReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return
        if (!AppGraph.settings.listening) return
        val event = try {
            parseEvent(intent)
        } catch (e: Exception) {
            null
        } ?: return

        // 锁屏时进程可能只是被这条广播临时拉起来的，onReceive 一返回就可能被回收，
        // 发送还没完成就断了。用 goAsync 把进程留住，并且持一个短时唤醒锁，
        // 避免 CPU 在深睡状态下还没发完请求就休眠（尤其华为等 ROM 锁屏断网/冻结时）。
        val pendingResult = goAsync()
        val wakeLock = acquireWakeLock(context)
        val job = try {
            Relay.submit(context, event)
        } catch (e: Exception) {
            null
        }
        if (job == null) {
            wakeLock?.let { runCatching { it.release() } }
            pendingResult.finish()
            return
        }
        AppGraph.scope.launch {
            try {
                withTimeoutOrNull(HOLD_MILLIS) { job.join() }
            } finally {
                wakeLock?.let { runCatching { it.release() } }
                pendingResult.finish()
            }
        }
    }

    private fun acquireWakeLock(context: Context): PowerManager.WakeLock? {
        val pm = context.getSystemService<PowerManager>() ?: return null
        return runCatching {
            pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "AirBridge:sms-forward").apply {
                setReferenceCounted(false)
                acquire(HOLD_MILLIS + 2_000L)
            }
        }.getOrNull()
    }

    private fun parseEvent(intent: Intent): RelayEvent? {
        val messages = Telephony.Sms.Intents.getMessagesFromIntent(intent) ?: return null
        if (messages.isEmpty()) return null

        val sender = messages.first().displayOriginatingAddress
            ?: messages.first().originatingAddress
            ?: "未知号码"
        val body = messages.joinToString("") { it.displayMessageBody ?: it.messageBody.orEmpty() }
        if (body.isBlank()) return null

        val slot = intent.getIntExtra("subscription", -1)
            .takeIf { it >= 0 }
            ?: intent.getIntExtra("android.telephony.extra.SUBSCRIPTION_INDEX", -1)
        val timestamp = messages.maxOf { it.timestampMillis }
        val code = VerificationCode.extract(body)
        val title = if (code != null) "验证码 $code · $sender" else "短信 · $sender"
        return RelayEvent(EventType.SMS, sender, title, body, code, slot, timestamp, replyable = true)
    }

    private companion object {
        const val HOLD_MILLIS = 8_000L
    }
}

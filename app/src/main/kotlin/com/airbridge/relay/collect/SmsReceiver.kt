package com.airbridge.relay.collect

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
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
        val messages = Telephony.Sms.Intents.getMessagesFromIntent(intent) ?: return
        if (messages.isEmpty()) return

        val sender = messages.first().displayOriginatingAddress
            ?: messages.first().originatingAddress
            ?: "未知号码"
        val body = messages.joinToString("") { it.displayMessageBody ?: it.messageBody.orEmpty() }
        if (body.isBlank()) return

        val slot = intent.getIntExtra("subscription", -1)
            .takeIf { it >= 0 }
            ?: intent.getIntExtra("android.telephony.extra.SUBSCRIPTION_INDEX", -1)
        val timestamp = messages.maxOf { it.timestampMillis }
        val code = VerificationCode.extract(body)
        val title = if (code != null) "验证码 $code · $sender" else "短信 · $sender"

        // 锁屏时进程可能只是被这条广播临时拉起来的，onReceive 一返回就可能被回收，
        // 发送还没完成就断了。用 goAsync 把进程留住，最多等 8 秒（广播超时是 10 秒）。
        val pendingResult = goAsync()
        val job = Relay.submit(
            context,
            RelayEvent(EventType.SMS, sender, title, body, code, slot, timestamp)
        )
        AppGraph.scope.launch {
            withTimeoutOrNull(HOLD_MILLIS) { job?.join() }
            pendingResult.finish()
        }
    }

    private companion object {
        const val HOLD_MILLIS = 8_000L
    }
}

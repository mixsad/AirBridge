package com.airbridge.relay.collect

import android.content.Context
import android.provider.CallLog
import android.telephony.PhoneStateListener
import android.telephony.TelephonyManager
import com.airbridge.relay.core.AppGraph
import com.airbridge.relay.core.EventType
import com.airbridge.relay.core.Relay
import com.airbridge.relay.core.RelayEvent
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 监听来电状态。
 * 号码需要 READ_CALL_LOG；拿不到号码时由 [NotificationCollector] 读拨号盘通知兜底。
 * 来电通知会附带号码归属地、来电时间，未接来电在挂机后再查通话记录补全响铃时长等详情。
 */
@Suppress("DEPRECATION")
object CallCollector {

    /** 挂机后等系统把通话记录写进 CallLog 再查，避免拿到上一次通话。 */
    private const val CALL_LOG_DELAY_MILLIS = 900L

    @Volatile
    private var lastRingingAt = 0L

    private var lastState = TelephonyManager.CALL_STATE_IDLE
    private var ringing = false
    private var ringingNumber: String? = null
    private var ringingStartedAt = 0L
    private var answered = false
    private var listener: PhoneStateListener? = null

    fun sawRingingRecently(): Boolean = System.currentTimeMillis() - lastRingingAt < 8_000

    fun start(context: Context) {
        if (listener != null) return
        val telephony = context.getSystemService(TelephonyManager::class.java) ?: return
        synchronized(this) { resetState() }
        val stateListener = object : PhoneStateListener() {
            override fun onCallStateChanged(state: Int, phoneNumber: String?) {
                handle(context, state, phoneNumber)
            }
        }
        listener = stateListener
        runCatching { telephony.listen(stateListener, PhoneStateListener.LISTEN_CALL_STATE) }
    }

    fun stop(context: Context) {
        val telephony = context.getSystemService(TelephonyManager::class.java) ?: return
        listener?.let { runCatching { telephony.listen(it, PhoneStateListener.LISTEN_NONE) } }
        listener = null
        synchronized(this) { resetState() }
    }

    /** 停止监听期间来电状态可能已经变过，重新开始监听时把上一次状态清掉，避免下一次响铃被当成重复状态吃掉。 */
    private fun resetState() {
        lastState = TelephonyManager.CALL_STATE_IDLE
        ringing = false
        answered = false
        ringingNumber = null
        ringingStartedAt = 0L
    }

    @Synchronized
    private fun handle(context: Context, state: Int, number: String?) {
        if (state == lastState) return
        lastState = state
        val app = context.applicationContext
        val listening = AppGraph.settings.listening
        when (state) {
            TelephonyManager.CALL_STATE_RINGING -> {
                val now = System.currentTimeMillis()
                lastRingingAt = now
                ringing = true
                answered = false
                ringingStartedAt = now
                ringingNumber = number?.takeIf { it.isNotBlank() }
                if (listening) {
                    val body = CallDetails.incomingBody(
                        app,
                        ringingNumber,
                        now,
                        missed = false,
                        options = AppGraph.settings.callDetailOptions
                    )
                    Relay.submit(
                        app,
                        RelayEvent(EventType.CALL, "call", "来电", body, timestamp = now)
                    )
                }
            }

            TelephonyManager.CALL_STATE_OFFHOOK -> if (ringing) answered = true

            TelephonyManager.CALL_STATE_IDLE -> {
                val missed = ringing && !answered
                val caller = ringingNumber
                val startedAt = ringingStartedAt
                val now = System.currentTimeMillis()
                ringing = false
                answered = false
                ringingNumber = null
                ringingStartedAt = 0L
                // 开了无应答转移时，响铃后被网络转走也会回到 IDLE，这不是未接来电
                if (listening && missed && !AppGraph.settings.callForwardActive) {
                    val ringSeconds = ((now - startedAt) / 1000L).toInt().coerceAtLeast(0)
                    AppGraph.scope.launch {
                        delay(CALL_LOG_DELAY_MILLIS)
                        val log = CallDetails.latestLog(app, CallLog.Calls.MISSED_TYPE, caller, startedAt)
                        val time = log?.date?.takeIf { it > 0L } ?: startedAt
                        val body = CallDetails.incomingBody(
                            app,
                            caller,
                            time,
                            missed = true,
                            log = log,
                            ringSeconds = ringSeconds,
                            options = AppGraph.settings.callDetailOptions
                        )
                        Relay.submit(
                            app,
                            RelayEvent(EventType.MISSED_CALL, "call", "未接来电", body, timestamp = time)
                        )
                    }
                }
            }
        }
    }
}

package com.airbridge.relay.collect

import android.content.Context
import android.telephony.PhoneStateListener
import android.telephony.TelephonyManager
import com.airbridge.relay.core.AppGraph
import com.airbridge.relay.core.EventType
import com.airbridge.relay.core.Relay
import com.airbridge.relay.core.RelayEvent

/**
 * 监听来电状态。
 * 号码需要 READ_CALL_LOG；拿不到号码时由 [NotificationCollector] 读拨号盘通知兜底。
 */
@Suppress("DEPRECATION")
object CallCollector {

    @Volatile
    private var lastRingingAt = 0L

    private var lastState = TelephonyManager.CALL_STATE_IDLE
    private var ringing = false
    private var ringingNumber: String? = null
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
    }

    @Synchronized
    private fun handle(context: Context, state: Int, number: String?) {
        if (state == lastState) return
        lastState = state
        val listening = AppGraph.settings.listening
        when (state) {
            TelephonyManager.CALL_STATE_RINGING -> {
                lastRingingAt = System.currentTimeMillis()
                ringing = true
                answered = false
                ringingNumber = number?.takeIf { it.isNotBlank() }
                if (listening) {
                    Relay.submit(
                        context,
                        RelayEvent(EventType.CALL, "call", "来电", ringingNumber ?: "未知号码")
                    )
                }
            }

            TelephonyManager.CALL_STATE_OFFHOOK -> if (ringing) answered = true

            TelephonyManager.CALL_STATE_IDLE -> {
                // 开了无应答转移时，响铃后被网络转走也会回到 IDLE，这不是未接来电
                if (listening && ringing && !answered && !AppGraph.settings.callForwardActive) {
                    Relay.submit(
                        context,
                        RelayEvent(EventType.MISSED_CALL, "call", "未接来电", ringingNumber ?: "未知号码")
                    )
                }
                ringing = false
                answered = false
                ringingNumber = null
            }
        }
    }
}

package com.airbridge.relay.quick

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** 小组件 / 常驻通知的快捷动作广播出口；不导出的显式 PendingIntent 才能触发。 */
class RelayControlReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = QuickAction.fromWire(intent?.action) ?: return
        QuickControlCenter.perform(context, action)
    }
}

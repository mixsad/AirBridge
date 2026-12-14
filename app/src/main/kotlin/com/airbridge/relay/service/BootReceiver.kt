package com.airbridge.relay.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.airbridge.relay.core.AppGraph

/** 开机 / 应用更新后重新拉起前台服务。 */
class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED ->
                if (AppGraph.settings.listening) {
                    runCatching { RelayService.start(context) }
                }
        }
    }
}

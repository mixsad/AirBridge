package com.airbridge.relay.quick

import android.app.Activity
import android.os.Bundle

/**
 * 透明中转页：Android 12+ 禁止后台启动前台服务，
 * 从小组件 / 磁贴“开启监听”时先拉起这个页面，让进程进入前台后再启动 RelayService，随后立刻关闭。
 */
class QuickControlActivity : Activity() {

    private var handled = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        overridePendingTransition(0, 0)
    }

    override fun onResume() {
        super.onResume()
        if (handled) {
            finish()
            return
        }
        handled = true
        val action = QuickAction.fromWire(intent?.action)
        if (action != null) QuickControlCenter.perform(this, action)
        finish()
        overridePendingTransition(0, 0)
    }
}

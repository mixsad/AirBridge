package com.airbridge.relay.collect

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.airbridge.relay.core.AppGraph
import com.airbridge.relay.core.EventType
import com.airbridge.relay.core.Relay
import com.airbridge.relay.core.RelayEvent
import com.airbridge.relay.core.VerificationCode

/** 读取本机通知。同时承担来电号码的兜底来源（读拨号盘通知）。 */
class NotificationCollector : NotificationListenerService() {

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (!AppGraph.settings.listening) return
        val notification = sbn?.notification ?: return
        val pkg = sbn.packageName
        if (pkg == packageName) return

        val isCall = notification.category == Notification.CATEGORY_CALL
        if (isCall) {
            // 通话状态监听已经上报过就不重复
            if (CallCollector.sawRingingRecently()) return
        } else {
            if (sbn.isOngoing) return
            if (notification.flags and Notification.FLAG_GROUP_SUMMARY != 0) return
        }

        val extras = notification.extras
        val title = extras?.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        val text = extras?.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()?.trim()
            ?: extras?.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim()
            ?: ""
        val sub = extras?.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString()?.trim().orEmpty()
        if (title.isEmpty() && text.isEmpty()) return

        AppGraph.settings.noteRecentPackage(pkg)

        val body = listOf(text, sub).filter { it.isNotEmpty() }.joinToString("\n")
        val event = if (isCall) {
            RelayEvent(EventType.CALL, pkg, "来电", title.ifBlank { "未知号码" }, null, -1, sbn.postTime)
        } else {
            val label = appLabel(pkg)
            val code = VerificationCode.extract("$title $text")
            val displayTitle = when {
                label.isBlank() || title.isBlank() -> title.ifBlank { label }
                title.startsWith(label) -> title
                else -> "$label · $title"
            }
            RelayEvent(EventType.NOTIFICATION, pkg, displayTitle, body, code, -1, sbn.postTime)
        }
        Relay.submit(this, event)
    }

    private fun appLabel(pkg: String): String =
        KNOWN_LABELS[pkg]
            ?: runCatching {
                packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString()
            }.getOrDefault(pkg)

    private companion object {
        /** Android 11+ 的包可见性限制会让 getApplicationLabel 失败，常见 App 直接查表。 */
        val KNOWN_LABELS = mapOf(
            "com.tencent.mm" to "微信",
            "com.tencent.mobileqq" to "QQ",
            "com.eg.android.AlipayGphone" to "支付宝",
            "com.taobao.taobao" to "淘宝",
            "com.jingdong.app.mall" to "京东",
            "com.ss.android.ugc.aweme" to "抖音",
            "com.ss.android.lark" to "飞书",
            "com.alibaba.android.rimet" to "钉钉",
            "com.tencent.wework" to "企业微信",
            "cmb.pb" to "招商银行",
            "com.icbc" to "工商银行",
            "com.ccb.start" to "建设银行",
            "com.android.bankabc" to "农业银行",
            "com.boc.bocsoft.mobile" to "中国银行",
            "com.bankcomm.BankComm" to "交通银行",
            "com.yitong.mbank.psbc" to "邮储银行",
            "com.pingan.paces.ccms" to "平安银行",
            "com.cib.cibmb" to "兴业银行",
            "com.cmbchina.psbc" to "招商银行",
            "com.android.mms" to "短信",
            "com.google.android.apps.messaging" to "短信",
            "com.miui.dialer" to "电话",
            "com.android.dialer" to "电话",
            "com.hihonor.dialer" to "电话"
        )
    }
}

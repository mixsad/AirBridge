package com.airbridge.relay.collect

import android.app.Notification
import android.app.Person
import android.os.Build
import android.os.Bundle
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import com.airbridge.relay.core.AppGraph
import com.airbridge.relay.core.EventType
import com.airbridge.relay.core.Relay
import com.airbridge.relay.core.RelayEvent
import com.airbridge.relay.core.VerificationCode

/** 读取本机通知。同时承担来电号码的兜底来源（读拨号盘通知）。 */
class NotificationCollector : NotificationListenerService() {

    override fun onListenerConnected() {
        super.onListenerConnected()
        instance = this
    }

    override fun onDestroy() {
        if (instance === this) instance = null
        super.onDestroy()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        // 系统回调里抛异常会拖垮整个进程，这里兜住单条通知的解析异常
        runCatching { handle(sbn) }
    }

    private fun handle(sbn: StatusBarNotification?) {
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
        // 有些 App 使用自定义通知布局，会把标准字段写成占位文字 title / body，
        // 真正的标题和内容只画在 RemoteViews 里。这里要把占位符过滤掉。
        var sawPlaceholder = false

        fun take(value: CharSequence?): String {
            val text = value?.toString()?.trim().orEmpty()
            if (text.equals("title", ignoreCase = true) || text.equals("body", ignoreCase = true) ||
                text.equals(REDACTED_TEXT, ignoreCase = true)
            ) {
                sawPlaceholder = true
                return ""
            }
            return text
        }

        var title = take(extras?.getCharSequence(Notification.EXTRA_TITLE))
        val titleBig = take(extras?.getCharSequence(Notification.EXTRA_TITLE_BIG))
        val conversationTitle = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            take(extras?.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE))
        } else ""

        val bigText = take(extras?.getCharSequence(Notification.EXTRA_BIG_TEXT))
        val plainText = take(extras?.getCharSequence(Notification.EXTRA_TEXT))
        val summaryText = take(extras?.getCharSequence(Notification.EXTRA_SUMMARY_TEXT))
        val subText = take(extras?.getCharSequence(Notification.EXTRA_SUB_TEXT))
        val ticker = take(notification.tickerText)
        val lines = extras?.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)
            ?.map { take(it) }
            ?.filter { it.isNotEmpty() }
            .orEmpty()

        var text = bigText.ifEmpty { plainText }
        if (text.isEmpty()) text = summaryText
        if (text.isEmpty()) text = lines.joinToString("\n")
        if (text.isEmpty()) text = ticker

        // 会话样式的通知正文常放在 android.messages 里
        if (title.isEmpty() || text.isEmpty()) {
            val messaging = messagingText(extras)
            if (messaging != null) {
                if (title.isEmpty()) title = messaging.first.ifEmpty { conversationTitle }
                if (text.isEmpty()) text = messaging.second
            }
        }
        if (title.isEmpty()) title = conversationTitle.ifEmpty { titleBig }

        // 标准字段缺失或被占位符顶掉时，再从自定义通知布局里找真实文字
        if (text.isEmpty() || (!isCall && title.isEmpty())) {
            val recovered = remoteViewTexts(notification)
            if (recovered.isNotEmpty()) {
                if (title.isEmpty()) {
                    title = recovered.first()
                    if (text.isEmpty() && recovered.size > 1) {
                        text = recovered.drop(1).joinToString("\n")
                    }
                } else if (text.isEmpty()) {
                    val rest = recovered.filterNot { it == title }
                    if (rest.isNotEmpty()) text = rest.joinToString("\n")
                }
            }
        }

        if (isCall) {
            if (title.isEmpty() && text.isEmpty()) return
            val caller = title.ifBlank { text }.ifBlank { "未知号码" }
            AppGraph.settings.noteRecentPackage(pkg)
            val body = CallDetails.incomingBody(
                this,
                caller,
                sbn.postTime,
                missed = false,
                options = AppGraph.settings.callDetailOptions
            )
            Relay.submit(
                this,
                RelayEvent(EventType.CALL, pkg, "来电", body, null, -1, sbn.postTime)
            )
            return
        }

        val image = runCatching { NotificationImages.extract(this, notification, extras) }.getOrNull()
        val body = listOf(text, subText).filter { it.isNotEmpty() }.distinct().joinToString("\n")
            .ifEmpty {
                when {
                    image != null -> "[图片]"
                    sawPlaceholder -> "收到一条通知，请在手机上查看"
                    else -> ""
                }
            }
        if (title.isEmpty() && body.isEmpty()) return

        val label = appLabel(pkg)
        val code = VerificationCode.extract("$title $body")
        val displayTitle = when {
            label.isBlank() || title.isBlank() -> title.ifBlank { label }
            title.startsWith(label) -> title
            else -> "$label · $title"
        }

        AppGraph.settings.noteRecentPackage(pkg)
        Relay.submit(
            this,
            RelayEvent(
                type = EventType.NOTIFICATION,
                source = pkg,
                title = displayTitle,
                body = body,
                code = code,
                simSlot = -1,
                timestamp = sbn.postTime,
                image = image,
                notificationKey = sbn.key,
                replyable = com.airbridge.relay.reply.DirectReply.hasReplyAction(notification)
            )
        )
    }

    /** 会话样式（MessagingStyle）的最新一条：发送者 + 正文。 */
    @Suppress("DEPRECATION")
    private fun messagingText(extras: Bundle?): Pair<String, String>? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) return null
        val raw = extras?.getParcelableArray(Notification.EXTRA_MESSAGES) ?: return null
        val last = raw.lastOrNull() as? Bundle ?: return null
        val body = last.getCharSequence("text")?.toString()?.trim().orEmpty()
        if (body.isEmpty() || isPlaceholder(body)) return null
        val personName = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            (last.getParcelable("sender_person") as? Person)?.name
        } else null
        val sender = (personName ?: last.getCharSequence("sender"))
            ?.toString()?.trim().orEmpty()
        return sender.takeUnless { isPlaceholder(it) }.orEmpty() to body
    }

    /** 从自定义布局（RemoteViews）里提取真实文字，按出现顺序去重。 */
    @Suppress("DEPRECATION")
    private fun remoteViewTexts(notification: Notification): List<String> {
        val found = LinkedHashSet<String>()
        listOf(notification.contentView, notification.bigContentView, notification.headsUpContentView).forEach { views ->
            if (views == null) return@forEach
            runCatching {
                val root = views.apply(this, FrameLayout(this))
                collectTexts(root, found)
            }
        }
        return found.toList()
    }

    private fun collectTexts(view: View?, out: MutableSet<String>) {
        if (view == null) return
        if (view is TextView) {
            val text = view.text?.toString()?.trim().orEmpty()
            if (text.isNotEmpty() && !isPlaceholder(text) && !TIME_ONLY.matches(text)) out.add(text)
        }
        if (view is ViewGroup) {
            for (i in 0 until view.childCount) collectTexts(view.getChildAt(i), out)
        }
    }

    private fun isPlaceholder(value: String): Boolean =
        value.equals("title", ignoreCase = true) || value.equals("body", ignoreCase = true) ||
            value.equals(REDACTED_TEXT, ignoreCase = true)

    private fun appLabel(pkg: String): String =
        KNOWN_LABELS[pkg]
            ?: runCatching {
                packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString()
            }.getOrDefault(pkg)

    companion object {
        @Volatile
        internal var instance: NotificationCollector? = null

        /** Android 15+ 对含验证码的通知做 OTP 脱敏时，未受信任的通知监听器会读到这段占位文字。 */
        const val REDACTED_TEXT = "Sensitive notification content hidden"

        val TIME_ONLY = Regex("^[0-9]{1,2}[:：][0-9]{2}$")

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
            "com.coolapk.market" to "酷安",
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

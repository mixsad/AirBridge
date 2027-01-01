package com.airbridge.relay.reply

import android.app.Notification
import android.app.RemoteInput
import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.provider.Telephony
import android.service.notification.StatusBarNotification
import com.airbridge.relay.collect.NotificationCollector
import com.airbridge.relay.core.EventType

/**
 * 发送端执行回复：找到原通知的「快捷回复」动作（RemoteInput），把文字交给系统提交。
 *
 * 不打开微信 / 短信界面，也不需要无障碍权限；原通知被清掉或应用通知没有回复动作时会失败，
 * 由接收端展示明确的失败原因。
 */
internal object DirectReply {

    data class Outcome(val ok: Boolean, val reason: String? = null)

    fun hasReplyAction(notification: Notification?): Boolean = replyAction(notification) != null

    fun execute(context: Context, target: ReplyTarget, text: String): Outcome {
        val listener = NotificationCollector.instance
            ?: return Outcome(false, ReplyProtocol.REASON_LISTENER_OFF)
        val active = runCatching { listener.activeNotifications }.getOrNull()
            ?: return Outcome(false, ReplyProtocol.REASON_LISTENER_OFF)
        val sbn = if (target.type == EventType.SMS.wire) {
            val lookup = findSmsNotification(context, target, active)
            lookup.sbn ?: return Outcome(
                false,
                if (lookup.redacted) ReplyProtocol.REASON_REDACTED else ReplyProtocol.REASON_NOT_FOUND
            )
        } else {
            target.notificationKey?.let { key -> active.firstOrNull { it.key == key } }
                ?: return Outcome(false, ReplyProtocol.REASON_NOT_FOUND)
        }
        val action = replyAction(sbn.notification)
            ?: return Outcome(false, ReplyProtocol.REASON_UNSUPPORTED)
        return runCatching {
            submit(context, action, text)
            Outcome(true)
        }.getOrElse { Outcome(false, ReplyProtocol.REASON_FAILED) }
    }

    private fun replyAction(notification: Notification?): Notification.Action? =
        notification?.actions?.firstOrNull { action ->
            action.remoteInputs?.any { !it.resultKey.isNullOrBlank() } == true
        }

    private fun submit(context: Context, action: Notification.Action, text: String) {
        val inputs = action.remoteInputs?.filter { !it.resultKey.isNullOrBlank() } ?: return
        val results = Bundle().apply {
            inputs.forEach { input -> putString(input.resultKey, text) }
        }
        val intent = Intent().apply {
            inputs.toTypedArray().let { array -> RemoteInput.addResultsToIntent(array, this, results) }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            RemoteInput.setResultsSource(intent, RemoteInput.SOURCE_FREE_FORM_INPUT)
        }
        action.actionIntent.send(context, 0, intent)
    }

    private data class SmsLookup(val sbn: StatusBarNotification?, val redacted: Boolean = false)

    /**
     * 短信通知由系统短信 App 发出，按默认短信包名 + 发件号码 / 正文片段匹配。
     *
     * 只按通知内容匹配，不凭时间猜测：多条会话同时存在时，猜错会把回复发给别的联系人。
     * 通知内容被系统隐藏时明确返回失败，由接收端提示原因。
     */
    private fun findSmsNotification(
        context: Context,
        target: ReplyTarget,
        active: Array<StatusBarNotification>
    ): SmsLookup {
        val smsPackage = defaultSmsPackage(context) ?: return SmsLookup(null)
        val candidates = active.filter {
            it.packageName == smsPackage && hasReplyAction(it.notification)
        }
        if (candidates.isEmpty()) return SmsLookup(null)
        val number = target.source.filter { it.isDigit() }.ifBlank { target.source }
        val bodyHint = target.body.take(24)
        val matching = candidates.filter { sbn ->
            val texts = notificationTexts(sbn.notification)
            texts.any { text ->
                (number.isNotBlank() && text.contains(number)) ||
                    (bodyHint.isNotBlank() && text.contains(bodyHint))
            }
        }
        if (matching.isNotEmpty()) return SmsLookup(matching.maxByOrNull { it.postTime })
        val redacted = candidates.any { sbn ->
            notificationTexts(sbn.notification).any { it == NotificationCollector.REDACTED_TEXT }
        }
        return SmsLookup(null, redacted)
    }

    /** Android 10+ 默认短信应用由 RoleManager 管理，旧接口在部分系统上取不到。 */
    private fun defaultSmsPackage(context: Context): String? {
        val byRole = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) runCatching {
            val roles = context.getSystemService(RoleManager::class.java) ?: return@runCatching null
            if (roles.isRoleHeld(RoleManager.ROLE_SMS)) {
                Settings.Secure.getString(context.contentResolver, "sms_default_application")
            } else null
        }.getOrNull() else null
        return byRole?.takeIf { it.isNotBlank() }
            ?: runCatching { Telephony.Sms.getDefaultSmsPackage(context) }.getOrNull()
    }

    private fun notificationTexts(notification: Notification): List<String> {
        val extras = notification.extras ?: return emptyList()
        val out = ArrayList<String>()
        listOf(
            Notification.EXTRA_TITLE,
            Notification.EXTRA_TITLE_BIG,
            Notification.EXTRA_TEXT,
            Notification.EXTRA_BIG_TEXT,
            Notification.EXTRA_SUB_TEXT,
            Notification.EXTRA_SUMMARY_TEXT,
            Notification.EXTRA_CONVERSATION_TITLE
        ).forEach { key ->
            extras.getCharSequence(key)?.toString()?.takeIf { it.isNotBlank() }?.let(out::add)
        }
        extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)
            ?.forEach { line -> line?.toString()?.takeIf { it.isNotBlank() }?.let(out::add) }
        return out
    }
}

package com.airbridge.relay.telephony

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.telephony.SubscriptionManager
import android.telephony.TelephonyManager
import java.util.Locale

/**
 * 运营商呼叫转移（MMI 码）。
 *
 * 无条件 `**21*号码#`，无应答 `**61*号码#`，遇忙 `**67*`，不可及 `**62*`；
 * 查询 `*#21#` 等，取消 `##21#` 等。
 * 优先用 USSD 接口；被系统拒绝或返回失败文本时退回系统拨号盘（需要前台，后台任务不启用）。
 */
object CallForwardingManager {

    const val MODE_ALWAYS = "ALWAYS"
    const val MODE_NO_ANSWER = "NO_ANSWER"
    const val MODE_BUSY = "BUSY"
    const val MODE_UNREACHABLE = "UNREACHABLE"

    enum class Action { ACTIVATE, QUERY, CANCEL }

    data class Outcome(val message: String, val viaDialer: Boolean, val failed: Boolean = false)

    /** 全部转移类型。关闭时要逐个取消，只关一种会留下其它类型。 */
    val ALL_MODES = listOf(MODE_ALWAYS, MODE_NO_ANSWER, MODE_BUSY, MODE_UNREACHABLE)

    /** 转移类型的中文名，用于提示。 */
    fun modeLabel(mode: String): String = when (mode) {
        MODE_ALWAYS -> "无条件"
        MODE_NO_ANSWER -> "无应答"
        MODE_BUSY -> "遇忙"
        else -> "不可及"
    }

    fun serviceCode(mode: String): String = when (mode) {
        MODE_ALWAYS -> "21"
        MODE_NO_ANSWER -> "61"
        MODE_BUSY -> "67"
        else -> "62"
    }

    /**
     * 清理用户输入的号码：去掉空格、横线、括号、+ 号，全角数字转半角，只保留数字。
     * 带空格、全角字符或 +86 前缀的号码直接拼进 MMI，部分机型/运营商会被判成「MMI 无效」。
     * 格式不对返回空串。
     */
    fun normalizeNumber(raw: String): String {
        val digits = StringBuilder()
        var plusAtStart = false
        for ((index, ch) in raw.trim().withIndex()) {
            val c = when (ch) {
                in '\uFF10'..'\uFF19' -> '0' + (ch - '\uFF10')
                '\uFF0B' -> '+'
                else -> ch
            }
            when {
                c.isDigit() -> digits.append(c)
                c == '+' -> if (index == 0) plusAtStart = true else return ""
                c == ' ' || c == '-' || c == '(' || c == ')' || c == '.' || c == '\u00A0' -> Unit
                else -> return ""
            }
        }
        if (plusAtStart && digits.isEmpty()) return ""
        var result = digits.toString()
        // 国内手机号统一成 11 位本地号，MMI 码里带 +86 在部分网络会被拒
        result = when {
            result.startsWith("0086") -> result.substring(4)
            result.length == 13 && result.startsWith("861") -> result.substring(2)
            else -> result
        }
        return if (TARGET_PATTERN.matches(result)) result else ""
    }

    fun mmi(action: Action, mode: String, number: String = ""): String {
        val service = serviceCode(mode)
        return when (action) {
            Action.ACTIVATE -> {
                val target = normalizeNumber(number).ifEmpty { number.trim() }
                "**$service*$target#"
            }
            Action.QUERY -> "*#$service#"
            Action.CANCEL -> "##$service#"
        }
    }

    /**
     * 实际使用的卡槽：用户选过且在用的卡就用它，否则优先用系统默认通话卡，单卡时直接用那张卡。
     * 双卡机器上用错卡发 MMI，轻则提示无效，重则转到另一张卡上。
     */
    fun effectiveSubId(context: Context, configured: Int): Int {
        val infos = runCatching {
            context.getSystemService(SubscriptionManager::class.java)?.activeSubscriptionInfoList
        }.getOrNull().orEmpty()
        if (infos.isEmpty()) {
            return if (SubscriptionManager.isValidSubscriptionId(configured)) {
                configured
            } else {
                SubscriptionManager.INVALID_SUBSCRIPTION_ID
            }
        }
        if (infos.any { it.subscriptionId == configured }) return configured
        val voice = runCatching { SubscriptionManager.getDefaultVoiceSubscriptionId() }
            .getOrDefault(SubscriptionManager.INVALID_SUBSCRIPTION_ID)
        if (infos.any { it.subscriptionId == voice }) return voice
        return infos.singleOrNull()?.subscriptionId ?: SubscriptionManager.INVALID_SUBSCRIPTION_ID
    }

    /** 有的系统/运营商用正常回调返回「MMI 无效」之类的失败文本，需要按失败处理。 */
    fun isFailureResponse(text: String): Boolean {
        if (text.isBlank()) return false
        val lower = text.lowercase(Locale.ROOT)
        return FAILURE_WORDS.any { lower.contains(it) }
    }

    fun execute(
        context: Context,
        subId: Int,
        mmi: String,
        allowDialerFallback: Boolean = true,
        checkFailureText: Boolean = true,
        onResult: (Outcome) -> Unit
    ) {
        val base = context.getSystemService(TelephonyManager::class.java)
        val sub = effectiveSubId(context, subId)
        val telephony = if (SubscriptionManager.isValidSubscriptionId(sub)) {
            runCatching { base?.createForSubscriptionId(sub) }.getOrNull() ?: base
        } else {
            base
        }
        if (telephony == null) {
            onResult(Outcome("无法获取电话服务", false, failed = true))
            return
        }

        try {
            telephony.sendUssdRequest(
                mmi,
                object : TelephonyManager.UssdResponseCallback() {
                    override fun onReceiveUssdResponse(
                        telephonyManager: TelephonyManager,
                        request: String,
                        response: CharSequence
                    ) {
                        val text = response.toString().trim()
                        if (checkFailureText && isFailureResponse(text)) {
                            val reason = "运营商返回：$text"
                            if (allowDialerFallback) dialFallback(context, mmi, reason, onResult)
                            else onResult(Outcome(text, false, failed = true))
                        } else {
                            onResult(Outcome(text.ifBlank { "已执行" }, false))
                        }
                    }

                    override fun onReceiveUssdResponseFailed(
                        telephonyManager: TelephonyManager,
                        request: String,
                        failureCode: Int
                    ) {
                        val reason = "USSD 执行失败（代码 $failureCode）"
                        if (allowDialerFallback) dialFallback(context, mmi, reason, onResult)
                        else onResult(Outcome(reason, false, failed = true))
                    }
                },
                Handler(Looper.getMainLooper())
            )
        } catch (e: Exception) {
            val reason = "USSD 执行异常：${e.message}"
            if (allowDialerFallback) dialFallback(context, mmi, reason, onResult)
            else onResult(Outcome(reason, false, failed = true))
        }
    }

    /**
     * 关闭全部呼叫转移：无条件、无应答、遇忙、不可及逐个取消。
     *
     * 运营商侧每个类型是独立开关，只关自己开的那一种，之前试过的会留下来继续转。
     * 必须依次执行（USSD 不能并发），每次间隔一下。
     */
    fun cancelAll(
        context: Context,
        subId: Int,
        onResult: (Outcome) -> Unit
    ) {
        val codes = ALL_MODES.map { mmi(Action.CANCEL, it) }
        val handler = Handler(Looper.getMainLooper())
        var index = 0
        var failures = 0

        fun step() {
            if (index >= codes.size) {
                val text = when {
                    failures == 0 -> "已关闭全部呼叫转移（${codes.size} 项）"
                    failures == codes.size -> "关闭失败，可拨打 ${codes.first()} 手动关闭，或联系运营商"
                    else -> "已尝试关闭 ${codes.size} 项，其中 $failures 项失败，建议用运营商 App 再确认"
                }
                onResult(Outcome(text, false, failed = failures == codes.size))
                return
            }
            val code = codes[index++]
            execute(context, subId, code, allowDialerFallback = false) { outcome ->
                if (outcome.failed) failures++
                handler.postDelayed({ step() }, STEP_DELAY_MILLIS)
            }
        }

        step()
    }

    /**
     * 退回系统拨号盘：只把 MMI 码填进去，由用户按拨号键。
     * 部分 ColorOS 等机型不允许应用直接发 MMI（或直接 ACTION_CALL 被拒），
     * 用用户手动拨号走系统来电转接流程最稳。
     */
    private fun dialFallback(context: Context, mmi: String, reason: String, onResult: (Outcome) -> Unit) {
        val intent = Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", mmi, null))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            context.startActivity(intent)
            onResult(Outcome("$reason\n已打开系统拨号盘并填好 $mmi，请按拨号键确认", true))
        } catch (e: Exception) {
            onResult(Outcome("$reason\n拨号盘打开失败：${e.message}，请手动拨打 $mmi", true, failed = true))
        }
    }

    private const val STEP_DELAY_MILLIS = 1_200L

    private val TARGET_PATTERN = Regex("^\\d{3,20}$")

    private val FAILURE_WORDS = listOf(
        "无效", "失败", "错误", "不支持", "未开通", "未办理", "未注册", "禁止", "拒绝", "异常", "繁忙",
        "invalid", "fail", "error", "unsupported", "not supported", "not allowed",
        "not provisioned", "denied", "forbidden", "unavailable", "unable", "rejected"
    )

    /** 当前可用的卡槽：subscriptionId to 展示名。 */
    fun simSlots(context: Context): List<Pair<Int, String>> {
        val manager = context.getSystemService(SubscriptionManager::class.java) ?: return emptyList()
        val infos = runCatching { manager.activeSubscriptionInfoList }.getOrNull().orEmpty()
        return infos.map { info ->
            val parts = listOfNotNull(
                info.displayName?.toString()?.takeIf { it.isNotBlank() },
                info.carrierName?.toString()?.takeIf { it.isNotBlank() },
                runCatching { info.number }.getOrNull()?.takeIf { it.isNotBlank() }
            )
            info.subscriptionId to parts.joinToString(" · ").ifBlank { "卡槽 ${info.simSlotIndex + 1}" }
        }
    }
}

package com.airbridge.relay.telephony

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.telephony.SubscriptionManager
import android.telephony.TelephonyManager

/**
 * 运营商呼叫转移（MMI 码）。
 *
 * 无条件 `**21*号码#`，无应答 `**61*号码#`，遇忙 `**67*`，不可及 `**62*`；
 * 查询 `*#21#` 等，取消 `##21#` 等。
 * 优先用 USSD 接口；被系统拒绝时退回拨号盘（需要前台，后台任务不启用）。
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

    fun mmi(action: Action, mode: String, number: String = ""): String {
        val service = serviceCode(mode)
        return when (action) {
            Action.ACTIVATE -> "**$service*$number#"
            Action.QUERY -> "*#$service#"
            Action.CANCEL -> "##$service#"
        }
    }

    fun execute(
        context: Context,
        subId: Int,
        mmi: String,
        allowDialerFallback: Boolean = true,
        onResult: (Outcome) -> Unit
    ) {
        val base = context.getSystemService(TelephonyManager::class.java)
        val telephony = if (subId >= 0 && SubscriptionManager.isValidSubscriptionId(subId)) {
            runCatching { base?.createForSubscriptionId(subId) }.getOrNull() ?: base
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
                        onResult(Outcome(response.toString().ifBlank { "已执行" }, false))
                    }

                    override fun onReceiveUssdResponseFailed(
                        telephonyManager: TelephonyManager,
                        request: String,
                        failureCode: Int
                    ) {
                        if (allowDialerFallback) dialFallback(context, mmi, onResult)
                        else onResult(Outcome("USSD 执行失败（代码 $failureCode）", false, failed = true))
                    }
                },
                Handler(Looper.getMainLooper())
            )
        } catch (e: Exception) {
            if (allowDialerFallback) dialFallback(context, mmi, onResult)
            else onResult(Outcome("USSD 执行异常：${e.message}", false, failed = true))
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

    private fun dialFallback(context: Context, mmi: String, onResult: (Outcome) -> Unit) {
        val intent = Intent(Intent.ACTION_CALL, Uri.fromParts("tel", mmi, null))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            context.startActivity(intent)
            onResult(Outcome("已通过拨号盘执行，请在弹窗中确认结果", true))
        } catch (e: Exception) {
            onResult(Outcome("执行失败：${e.message}", true, failed = true))
        }
    }

    private const val STEP_DELAY_MILLIS = 1_200L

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

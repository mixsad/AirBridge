package com.airbridge.relay.core

import android.content.Context
import com.airbridge.relay.work.FlushScheduler
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** 采集层的统一入口：过滤 → 去重 → 入队 → 立即发送（失败由 WorkManager 兜底重试）。 */
object Relay {

    /** 返回发送任务的 Job；被规则过滤或去重时返回 null。 */
    fun submit(context: Context, event: RelayEvent): Job? {
        val app = context.applicationContext
        // 接收端不转发本机消息，否则两台手机互收会绕成环
        if (AppGraph.settings.receiverRole) return null
        // 关闭监听后不再处理采集事件；手动测试推送与手动发送的文字仍放行
        if (!AppGraph.settings.listening && event.type != EventType.TEST && event.type != EventType.TEXT) return null
        val rules = AppGraph.settings.rules
        val filtered = RuleEngine.evaluate(event, rules) ?: return null
        if (filtered.type != EventType.TEST && filtered.type != EventType.TEXT &&
            Dedupe.isDuplicate(filtered, rules.dedupeSeconds)
        ) return null

        return AppGraph.scope.launch {
            MessageQueue.enqueue(app, DeviceSignature.applyCurrent(filtered))
            FlushScheduler.backup(app)
            MessageQueue.flush(app)
        }
    }
}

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
        val rules = AppGraph.settings.rules
        val filtered = RuleEngine.evaluate(event, rules) ?: return null
        if (Dedupe.isDuplicate(filtered, rules.dedupeSeconds)) return null

        return AppGraph.scope.launch {
            MessageQueue.enqueue(app, filtered)
            FlushScheduler.backup(app)
            MessageQueue.flush(app)
        }
    }
}

package com.airbridge.relay.core

import android.content.Context
import com.airbridge.relay.data.AppDatabase
import com.airbridge.relay.data.MessageEntity
import com.airbridge.relay.data.toEntity
import com.airbridge.relay.data.toEvent
import com.airbridge.relay.send.SendResult
import com.airbridge.relay.send.SenderRegistry
import com.airbridge.relay.util.Notify
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

object MessageQueue {
    const val MAX_ATTEMPTS = 5

    private const val BATCH_SIZE = 50
    private const val RETENTION_MILLIS = 30L * 24 * 60 * 60 * 1000
    private val mutex = Mutex()

    suspend fun enqueue(context: Context, event: RelayEvent): Long = withContext(Dispatchers.IO) {
        AppDatabase.get(context).messageDao().insert(event.toEntity())
    }

    /**
     * 发送所有待发消息。返回 true 表示没有需要重试的消息。
     * 已成功的通道会记录在消息上，重试时只补发失败的通道，避免重复推送。
     */
    suspend fun flush(context: Context): Boolean = mutex.withLock {
        val dao = AppDatabase.get(context).messageDao()
        val senders = SenderRegistry.enabled(AppGraph.settings)
        // 暂停期间连队列里已有的也不发，恢复后再补
        if (senders.isEmpty() || AppGraph.settings.rules.paused) return@withLock true

        var stuckCount = 0
        var lastError: String? = null
        for (message in dao.pending(BATCH_SIZE)) {
            val done = message.sentChannels.split(',').filter { it.isNotBlank() }.toMutableSet()
            var error: String? = null
            for (sender in senders.filter { it.id !in done }) {
                val result = runCatching {
                    sender.send(context, message.toEvent(), AppGraph.settings.channel(sender.id))
                }.getOrElse { SendResult.Err(it.message ?: it.javaClass.simpleName) }
                when (result) {
                    is SendResult.Ok -> done += sender.id
                    is SendResult.Err -> error = "${sender.displayName}: ${result.message}"
                }
            }

            val attempts = message.attempts + 1
            val channels = done.joinToString(",")
            when {
                senders.all { it.id in done } -> dao.updateResult(
                    message.id, MessageEntity.STATUS_SENT, attempts, null, System.currentTimeMillis(), channels
                )
                attempts >= MAX_ATTEMPTS -> dao.updateResult(
                    message.id, MessageEntity.STATUS_FAILED, attempts, error, null, channels
                )
                else -> {
                    dao.updateResult(message.id, MessageEntity.STATUS_PENDING, attempts, error, null, channels)
                    stuckCount++
                    lastError = error
                }
            }
        }

        val cutoff = System.currentTimeMillis() - RETENTION_MILLIS
        dao.purge(cutoff)
        com.airbridge.relay.util.ImageStore.purgeDir(context, com.airbridge.relay.util.ImageStore.sendDir(context), cutoff)

        // 发不出去时在手机上提醒，不然锁屏后用户完全不知道
        if (stuckCount > 0) Notify.stuck(context, stuckCount, lastError) else Notify.clear(context)
        stuckCount == 0
    }
}

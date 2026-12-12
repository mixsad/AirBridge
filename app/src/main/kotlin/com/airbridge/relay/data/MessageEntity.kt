package com.airbridge.relay.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.airbridge.relay.core.EventType
import com.airbridge.relay.core.RelayEvent

@Entity(
    tableName = "messages",
    indices = [Index("status"), Index("createdAt")]
)
data class MessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val type: String,
    val source: String,
    val title: String,
    val body: String,
    val code: String?,
    val simSlot: Int,
    val createdAt: Long,
    val status: String = STATUS_PENDING,
    val attempts: Int = 0,
    val lastError: String? = null,
    val sentAt: Long? = null,
    /** 已成功发送的通道 id，逗号分隔 */
    val sentChannels: String = ""
) {
    companion object {
        const val STATUS_PENDING = "PENDING"
        const val STATUS_SENT = "SENT"
        const val STATUS_FAILED = "FAILED"
    }
}

fun RelayEvent.toEntity(): MessageEntity = MessageEntity(
    type = type.wire,
    source = source,
    title = title,
    body = body,
    code = code,
    simSlot = simSlot,
    createdAt = timestamp
)

fun MessageEntity.toEvent(): RelayEvent = RelayEvent(
    type = EventType.fromWire(type),
    source = source,
    title = title,
    body = body,
    code = code,
    simSlot = simSlot,
    timestamp = createdAt
)

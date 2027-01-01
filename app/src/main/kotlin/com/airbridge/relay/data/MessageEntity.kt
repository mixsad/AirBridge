package com.airbridge.relay.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.airbridge.relay.core.EventImage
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
    val sentChannels: String = "",
    /** 通知附带的图片本地路径，没有则为 null */
    val imagePath: String? = null,
    val imageMime: String? = null,
    @ColumnInfo(defaultValue = "0") val imageWidth: Int = 0,
    @ColumnInfo(defaultValue = "0") val imageHeight: Int = 0,
    @ColumnInfo(defaultValue = "0") val imageAnimated: Boolean = false,
    val imageName: String? = null,
    val notificationKey: String? = null,
    @ColumnInfo(defaultValue = "0") val replyable: Boolean = false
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
    createdAt = timestamp,
    imagePath = image?.path,
    imageMime = image?.mime,
    imageWidth = image?.width ?: 0,
    imageHeight = image?.height ?: 0,
    imageAnimated = image?.animated == true,
    imageName = image?.name,
    notificationKey = notificationKey,
    replyable = replyable
)

fun MessageEntity.toEvent(): RelayEvent = RelayEvent(
    type = EventType.fromWire(type),
    source = source,
    title = title,
    body = body,
    code = code,
    simSlot = simSlot,
    timestamp = createdAt,
    image = imagePath?.takeIf { it.isNotBlank() }?.let { path ->
        EventImage(
            path = path,
            mime = imageMime ?: "image/jpeg",
            width = imageWidth,
            height = imageHeight,
            animated = imageAnimated,
            name = imageName ?: "image"
        )
    },
    notificationKey = notificationKey,
    replyable = replyable
)

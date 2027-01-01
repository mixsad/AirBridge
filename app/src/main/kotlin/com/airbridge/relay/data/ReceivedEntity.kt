package com.airbridge.relay.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * 接收端收到的一条消息。
 *
 * 和发送队列 [MessageEntity] 分表存放：接收不需要重试、不需要通道记录，
 * 生命周期也完全不同（发送记录 30 天清一次，接收记录由用户手动清）。
 */
@Entity(tableName = "received", indices = [Index("receivedAt")])
data class ReceivedEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val type: String,
    val title: String,
    val body: String,
    val code: String?,
    val receivedAt: Long,
    /** 下载到本地的图片路径，没有则为 null */
    val imagePath: String? = null,
    val imageMime: String? = null,
    @ColumnInfo(defaultValue = "0") val imageWidth: Int = 0,
    @ColumnInfo(defaultValue = "0") val imageHeight: Int = 0,
    @ColumnInfo(defaultValue = "0") val imageAnimated: Boolean = false,
    val imageName: String? = null,
    /** 发送端 ntfy 消息 id；非空表示这条消息可以通过发送端快捷回复。 */
    val replyId: String? = null
)

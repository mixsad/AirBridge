package com.airbridge.relay.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ReceivedDao {

    @Insert
    suspend fun insert(entity: ReceivedEntity): Long

    @Query("SELECT * FROM received ORDER BY receivedAt DESC, id DESC LIMIT :limit")
    fun recent(limit: Int): Flow<List<ReceivedEntity>>

    @Query("SELECT * FROM received ORDER BY id DESC LIMIT 1")
    fun latest(): Flow<ReceivedEntity?>

    @Query("SELECT * FROM received WHERE id = :id LIMIT 1")
    suspend fun byId(id: Long): ReceivedEntity?

    @Query("DELETE FROM received WHERE receivedAt < :cutoff")
    suspend fun purge(cutoff: Long)

    @Query("DELETE FROM received")
    suspend fun clear()
}

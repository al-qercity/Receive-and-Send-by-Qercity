package com.alqercity.wirelessreceive.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ReceivedFileDao {
    @Query("SELECT * FROM received_files ORDER BY receivedAtMs DESC")
    fun observeAll(): Flow<List<ReceivedFileEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(file: ReceivedFileEntity): Long

    @Query("DELETE FROM received_files WHERE id = :id")
    suspend fun deleteById(id: Long)
}

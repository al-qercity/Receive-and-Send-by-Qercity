package com.alqercity.wirelessreceive.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface OutgoingFileDao {
    @Query("SELECT * FROM outgoing_files ORDER BY addedAtMs DESC")
    fun observeAll(): Flow<List<OutgoingFileEntity>>

    @Query("SELECT * FROM outgoing_files ORDER BY addedAtMs DESC")
    suspend fun getAll(): List<OutgoingFileEntity>

    @Query("SELECT * FROM outgoing_files WHERE shareId = :shareId LIMIT 1")
    suspend fun findByShareId(shareId: String): OutgoingFileEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(file: OutgoingFileEntity): Long

    @Query("DELETE FROM outgoing_files WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM outgoing_files")
    suspend fun deleteAll()
}

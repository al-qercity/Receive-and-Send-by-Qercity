package com.alqercity.wirelessreceive.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface TrustedBrowserDao {
    @Query("SELECT * FROM trusted_browsers ORDER BY lastSeenAtMs DESC")
    fun observeAll(): Flow<List<TrustedBrowserEntity>>

    @Query("SELECT * FROM trusted_browsers WHERE tokenHash = :tokenHash LIMIT 1")
    suspend fun findByTokenHash(tokenHash: String): TrustedBrowserEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(browser: TrustedBrowserEntity): Long

    @Query("UPDATE trusted_browsers SET lastSeenAtMs = :lastSeenAtMs, ipAddress = :ipAddress WHERE id = :id")
    suspend fun touch(id: Long, lastSeenAtMs: Long, ipAddress: String)

    @Query("DELETE FROM trusted_browsers WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM trusted_browsers")
    suspend fun deleteAll()
}

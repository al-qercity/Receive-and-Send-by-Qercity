package com.alqercity.wirelessreceive.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "trusted_browsers",
    indices = [Index(value = ["tokenHash"], unique = true)]
)
data class TrustedBrowserEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val tokenHash: String,
    val browserLabel: String,
    val ipAddress: String,
    val createdAtMs: Long,
    val lastSeenAtMs: Long
)

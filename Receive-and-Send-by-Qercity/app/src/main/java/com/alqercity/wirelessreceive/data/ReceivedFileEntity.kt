package com.alqercity.wirelessreceive.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "received_files")
data class ReceivedFileEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val displayName: String,
    val mimeType: String,
    val sizeBytes: Long,
    val receivedAtMs: Long,
    val contentUri: String,
    val destinationLabel: String
)

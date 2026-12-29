package com.alqercity.wirelessreceive.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "outgoing_files",
    indices = [Index(value = ["shareId"], unique = true)]
)
data class OutgoingFileEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val shareId: String,
    val displayName: String,
    val mimeType: String,
    val sizeBytes: Long,
    val contentUri: String,
    val addedAtMs: Long
)

package com.example.broke_ai_app.data

import androidx.room.Entity
import androidx.room.PrimaryKey

enum class QueueType {
    RECEIPT,
    NOTIFICATION
}

@Entity(tableName = "offline_requests")
data class OfflineRequestEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val type: QueueType,
    val payload: String,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val attempts: Int = 0
)

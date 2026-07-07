package com.example.broke_ai_app.data

import androidx.room.TypeConverter

class QueueConverters {
    @TypeConverter
    fun toQueueType(value: String): QueueType = QueueType.valueOf(value)

    @TypeConverter
    fun fromQueueType(value: QueueType): String = value.name
}

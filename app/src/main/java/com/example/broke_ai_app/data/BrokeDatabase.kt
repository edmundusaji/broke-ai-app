package com.example.broke_ai_app.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters

@Database(entities = [OfflineRequestEntity::class], version = 1, exportSchema = false)
@TypeConverters(QueueConverters::class)
abstract class BrokeDatabase : RoomDatabase() {
    abstract fun offlineRequestDao(): OfflineRequestDao

    companion object {
        @Volatile
        private var instance: BrokeDatabase? = null

        fun get(context: Context): BrokeDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    BrokeDatabase::class.java,
                    "broke-ai.db"
                ).build().also { instance = it }
            }
        }
    }
}

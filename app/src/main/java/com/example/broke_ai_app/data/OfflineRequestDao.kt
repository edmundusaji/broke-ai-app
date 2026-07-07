package com.example.broke_ai_app.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update

@Dao
interface OfflineRequestDao {
    @Insert
    suspend fun insert(request: OfflineRequestEntity): Long

    @Query("SELECT * FROM offline_requests ORDER BY createdAtMillis ASC")
    suspend fun getAll(): List<OfflineRequestEntity>

    @Query("SELECT COUNT(*) FROM offline_requests")
    suspend fun count(): Int

    @Update
    suspend fun update(request: OfflineRequestEntity)

    @Delete
    suspend fun delete(request: OfflineRequestEntity)
}

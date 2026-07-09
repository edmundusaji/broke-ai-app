package com.example.broke_ai_app.data

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.example.broke_ai_app.network.ApiClient
import com.example.broke_ai_app.network.ExpenseSummaryResponse
import com.example.broke_ai_app.network.NotificationRequest
import com.example.broke_ai_app.network.TransactionResponse
import com.example.broke_ai_app.worker.UploadQueueWorker
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.asRequestBody
import java.io.File

sealed class UploadOutcome {
    data class Uploaded(val transaction: TransactionResponse) : UploadOutcome()
    data class Queued(val reason: String) : UploadOutcome()
    data class Failed(val message: String) : UploadOutcome()
}

class ExpenseRepository(private val context: Context) {
    private val appContext = context.applicationContext
    private val dao = BrokeDatabase.get(appContext).offlineRequestDao()

    suspend fun uploadReceipt(file: File, queueOnFailure: Boolean = true): UploadOutcome {
        if (!file.exists() || file.length() == 0L) {
            return UploadOutcome.Failed("File struk kosong. Struknya belum sempat jadi bukti.")
        }

        return try {
            val body = file.asRequestBody("image/jpeg".toMediaType())
            val part = MultipartBody.Part.createFormData("file", file.name, body)
            val response = ApiClient.create(appContext).uploadReceipt(part)
            if (response.isSuccessful && response.body() != null) {
                UploadOutcome.Uploaded(response.body()!!)
            } else {
                queueReceiptIfNeeded(file, queueOnFailure, "Backend menolak struk (${response.code()}). Karena (${response.body()}).")
            }
        } catch (exception: Exception) {
            queueReceiptIfNeeded(file, queueOnFailure, exception.message ?: "Koneksi gagal.")
        }
    }

    suspend fun uploadNotification(text: String, queueOnFailure: Boolean = true): UploadOutcome {
        val cleanText = text.trim()
        if (cleanText.isBlank()) {
            return UploadOutcome.Failed("Teks notifikasi kosong.")
        }

        return try {
            val response = ApiClient.create(appContext).uploadNotification(NotificationRequest(cleanText))
            if (response.isSuccessful && response.body() != null) {
                UploadOutcome.Uploaded(response.body()!!)
            } else {
                queueNotificationIfNeeded(cleanText, queueOnFailure, "Backend menolak notifikasi (${response.code()}).")
            }
        } catch (exception: Exception) {
            queueNotificationIfNeeded(cleanText, queueOnFailure, exception.message ?: "Koneksi gagal.")
        }
    }

    suspend fun fetchSummary(month: Int, year: Int): ExpenseSummaryResponse? {
        return try {
            val response = ApiClient.create(appContext).getSummary(month, year)
            if (response.isSuccessful) response.body() else null
        } catch (e: Exception) {
            android.util.Log.e("BrokeAI", "Gagal tarik summary: ${e.message}", e)
            null
        }
    }

    suspend fun queuedCount(): Int = dao.count()

    suspend fun enqueueReceipt(file: File) {
        dao.insert(OfflineRequestEntity(type = QueueType.RECEIPT, payload = file.absolutePath))
        scheduleQueueWorker(appContext)
    }

    suspend fun enqueueNotification(text: String) {
        dao.insert(OfflineRequestEntity(type = QueueType.NOTIFICATION, payload = text.trim()))
        scheduleQueueWorker(appContext)
    }

    private suspend fun queueReceiptIfNeeded(file: File, queueOnFailure: Boolean, reason: String): UploadOutcome {
        return if (queueOnFailure) {
            enqueueReceipt(file)
            UploadOutcome.Queued(reason)
        } else {
            UploadOutcome.Failed(reason)
        }
    }

    private suspend fun queueNotificationIfNeeded(text: String, queueOnFailure: Boolean, reason: String): UploadOutcome {
        return if (queueOnFailure) {
            enqueueNotification(text)
            UploadOutcome.Queued(reason)
        } else {
            UploadOutcome.Failed(reason)
        }
    }

    companion object {
        private const val QUEUE_WORK_NAME = "broke-ai-upload-queue"

        fun scheduleQueueWorker(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val request = OneTimeWorkRequestBuilder<UploadQueueWorker>()
                .setConstraints(constraints)
                .build()
            WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
                QUEUE_WORK_NAME,
                ExistingWorkPolicy.KEEP,
                request
            )
        }
    }
}

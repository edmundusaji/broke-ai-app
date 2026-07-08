package com.example.broke_ai_app.worker

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.broke_ai_app.data.BrokeDatabase
import com.example.broke_ai_app.data.ExpenseRepository
import com.example.broke_ai_app.data.QueueType
import com.example.broke_ai_app.data.UploadOutcome
import java.io.File

class UploadQueueWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val dao = BrokeDatabase.get(applicationContext).offlineRequestDao()
        val repository = ExpenseRepository(applicationContext)
        val requests = dao.getAll()
        var shouldRetry = false

        for (request in requests) {
            val outcome = when (request.type) {
                QueueType.RECEIPT -> repository.uploadReceipt(File(request.payload), queueOnFailure = false)
                QueueType.NOTIFICATION -> repository.uploadNotification(request.payload, queueOnFailure = false)
            }

            when (outcome) {
                is UploadOutcome.Uploaded -> {
                    dao.delete(request)
                    if (request.type == QueueType.RECEIPT) {
                        File(request.payload).delete()
                    }
                }
                is UploadOutcome.Failed -> {
                    dao.update(request.copy(attempts = request.attempts + 1))
                    shouldRetry = true
                }
                is UploadOutcome.Queued -> shouldRetry = true
            }
        }

        return if (shouldRetry) Result.retry() else Result.success()
    }
}

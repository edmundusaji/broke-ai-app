package com.example.broke_ai_app.network

import okhttp3.MultipartBody
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.Multipart
import retrofit2.http.POST
import retrofit2.http.Part

interface BrokeApiService {
    @Multipart
    @POST("receipt")
    suspend fun uploadReceipt(
        @Part file: MultipartBody.Part
    ): Response<TransactionResponse>

    @POST("notification")
    suspend fun uploadNotification(
        @Body request: NotificationRequest
    ): Response<TransactionResponse>
}

package com.example.broke_ai_app.network

import com.google.gson.annotations.SerializedName

data class TransactionResponse(
    val id: Long?,
    val tanggal: String?,
    val jumlah: Double?,
    val kategori: String?,
    val merchant: String?,
    @SerializedName("tipeInput") val tipeInput: String?,
    @SerializedName("statusValidasi") val statusValidasi: String?
)

data class NotificationRequest(
    val text: String
)

data class LoginRequest(
    val username: String,
    val password: String
)

data class RegisterRequest(
    val namaLengkap: String,
    val username: String,
    val email: String,
    val password: String
)

data class LoginResponse(
    val token: String,
    val expiresIn: Long,
    val user: UserInfo?
)

data class UserInfo(
    val name: String?,
    val email: String?
)

data class AuthMessageResponse(
    val message: String?
)

data class CategorySummaryDTO(
    val kategori: String,
    val totalAmount: Double
)

data class ExpenseSummaryResponse(
    val totalExpense: Double,
    val categoryBreakdown: List<CategorySummaryDTO>
)

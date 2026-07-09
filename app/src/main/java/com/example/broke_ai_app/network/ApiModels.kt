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

data class CategorySummaryDTO(
    val kategori: String,
    val totalAmount: Double
)

data class ExpenseSummaryResponse(
    val totalExpense: Double,
    val categoryBreakdown: List<CategorySummaryDTO>
)
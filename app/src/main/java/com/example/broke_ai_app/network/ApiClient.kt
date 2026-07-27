package com.example.broke_ai_app.network

import android.content.Context
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit

object ApiClient {
    const val DEFAULT_BASE_URL = "http://192.168.1.9:8080/api/v1/"
    private const val PREFS_NAME = "broke_ai_prefs"
    private const val BASE_URL_KEY = "base_url"

    fun getBaseUrl(context: Context): String {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(BASE_URL_KEY, DEFAULT_BASE_URL)
            ?.normalizeBaseUrl()
            ?: DEFAULT_BASE_URL
    }

    fun saveBaseUrl(context: Context, baseUrl: String) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(BASE_URL_KEY, baseUrl.normalizeBaseUrl())
            .apply()
    }

    fun create(context: Context): BrokeApiService {
        val sessionManager = SessionManager.get(context)
        val logging = HttpLoggingInterceptor().apply {
            level = HttpLoggingInterceptor.Level.BASIC
        }
        val client = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .addInterceptor { chain ->
                val request = chain.request()
                val requestPath = request.url.encodedPath
                val isAuthRequest = requestPath.endsWith("/auth/login") || requestPath.endsWith("/auth/register")
                val requestBuilder = request.newBuilder()
                val tokenAtRequest = sessionManager.token()

                if (!isAuthRequest && tokenAtRequest.isNullOrBlank()) {
                    sessionManager.onUnauthorized?.invoke()
                    throw IllegalStateException("Authorization token is required for protected endpoints")
                }

                tokenAtRequest?.let { token ->
                    requestBuilder.header("Authorization", "Bearer $token")
                }

                val response = chain.proceed(requestBuilder.build())
                if (response.code == 401 && tokenAtRequest != null && tokenAtRequest == sessionManager.token()) {
                    sessionManager.onUnauthorized?.invoke()
                }
                response
            }
            .addInterceptor(logging)
            .build()

        return Retrofit.Builder()
            .baseUrl(getBaseUrl(context))
            .client(client)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(BrokeApiService::class.java)
    }

    private fun String.normalizeBaseUrl(): String {
        val trimmed = trim()
        if (trimmed.isBlank()) return DEFAULT_BASE_URL
        val withSlash = if (trimmed.endsWith("/")) trimmed else "$trimmed/"
        return withSlash
            .replace("/api/v1/expense/", "/api/v1/")
            .replace("/api/v1/auth/", "/api/v1/")
    }
}

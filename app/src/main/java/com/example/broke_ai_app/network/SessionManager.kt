package com.example.broke_ai_app.network

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import java.util.Locale

class SessionManager(context: Context) {
    private val appContext = context.applicationContext
    private val prefs: SharedPreferences by lazy { createPrefs() }

    var onUnauthorized: (() -> Unit)? = null

    fun saveSession(response: LoginResponse, username: String) {
        val expiresAt = System.currentTimeMillis() + (response.expiresIn * 1000L)
        prefs.edit()
            .putString(KEY_TOKEN, response.token)
            .putLong(KEY_EXPIRES_AT, expiresAt)
            .putString(KEY_USERNAME, username)
            .putString(KEY_NAME, response.user?.name.orEmpty())
            .putString(KEY_EMAIL, response.user?.email.orEmpty())
            .apply()
    }

    fun clear() {
        prefs.edit().clear().apply()
    }

    fun token(): String? = prefs.getString(KEY_TOKEN, null)?.takeIf { it.isNotBlank() }

    fun bearerPreview(): String {
        val token = token() ?: return "Authorization: Belum ada token"
        val suffix = token.takeLast(4).lowercase(Locale.US)
        val hoursLeft = ((prefs.getLong(KEY_EXPIRES_AT, 0L) - System.currentTimeMillis()) / 3_600_000L)
            .coerceAtLeast(0L)
        return "Authorization: Bearer ...$suffix - aktif ${hoursLeft}j"
    }

    fun isLoggedIn(): Boolean {
        val token = token() ?: return false
        return token.isNotBlank() && prefs.getLong(KEY_EXPIRES_AT, 0L) > System.currentTimeMillis()
    }

    fun profileName(): String = prefs.getString(KEY_NAME, null)
        ?.takeIf { it.isNotBlank() }
        ?: prefs.getString(KEY_USERNAME, "User").orEmpty()

    fun profileEmail(): String = prefs.getString(KEY_EMAIL, null)
        ?.takeIf { it.isNotBlank() }
        ?: "email belum tersedia"

    fun initials(): String {
        val parts = profileName().trim().split(Regex("\\s+")).filter { it.isNotBlank() }
        return when {
            parts.size >= 2 -> "${parts.first().first()}${parts.last().first()}".uppercase(Locale.US)
            parts.size == 1 -> parts.first().take(2).uppercase(Locale.US)
            else -> "BA"
        }
    }

    private fun createPrefs(): SharedPreferences {
        return try {
            val masterKey = MasterKey.Builder(appContext)
                .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                .build()
            EncryptedSharedPreferences.create(
                appContext,
                PREFS_NAME,
                masterKey,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
            )
        } catch (_: Exception) {
            appContext.getSharedPreferences("${PREFS_NAME}_fallback", Context.MODE_PRIVATE)
        }
    }

    companion object {
        private const val PREFS_NAME = "broke_ai_secure_session"
        private const val KEY_TOKEN = "token"
        private const val KEY_EXPIRES_AT = "expires_at"
        private const val KEY_USERNAME = "username"
        private const val KEY_NAME = "name"
        private const val KEY_EMAIL = "email"

        @Volatile
        private var instance: SessionManager? = null

        fun get(context: Context): SessionManager {
            return instance ?: synchronized(this) {
                instance ?: SessionManager(context).also { instance = it }
            }
        }
    }
}

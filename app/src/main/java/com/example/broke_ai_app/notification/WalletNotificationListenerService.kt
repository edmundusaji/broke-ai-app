package com.example.broke_ai_app.notification

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.example.broke_ai_app.data.ExpenseRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class WalletNotificationListenerService : NotificationListenerService() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        if (sbn.packageName !in ALLOWED_PACKAGES) return

        val extras = sbn.notification.extras ?: return
        val title = extras.getCharSequence("android.title")?.toString().orEmpty()
        val text = extras.getCharSequence("android.text")?.toString().orEmpty()
        val bigText = extras.getCharSequence("android.bigText")?.toString().orEmpty()
        val combined = listOf(title, text, bigText)
            .filter { it.isNotBlank() }
            .distinct()
            .joinToString(separator = "\n")
            .trim()

        if (combined.isBlank()) return

        serviceScope.launch {
            ExpenseRepository(applicationContext).uploadNotification(combined)
        }
    }

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        val ALLOWED_PACKAGES = setOf(
            "com.gojek.app",
            "ovo.id",
            "id.dana",
            "com.bca",
            "com.bca.mybca.omni.android",
            "com.bni",
            "id.co.bri.brimo"
        )
    }
}

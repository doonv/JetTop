package doonv.jettop

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.google.firebase.messaging.FirebaseMessaging
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import doonv.jettop.data.ApiClient
import doonv.jettop.data.LoginData
import doonv.jettop.data.PushRegistrationRequest
import doonv.jettop.data.loginDataStore
import doonv.jettop.data.settingsDataStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

private const val TAG = "JetTopFCM"
private const val CHANNEL_ID = "webtop_notifications"

private val registrationMutex = Mutex()

// Firebase may stop the service as soon as the callback returns.
private val registrationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

@Suppress("MissingFirebaseInstanceTokenRefresh")
class JetTopMessagingService : FirebaseMessagingService() {
    override fun onRegistered(installationId: String) {
        val context = applicationContext
        registrationScope.launch {
            try {
                val login = context.notificationLogin() ?: return@launch
                val response = ApiClient.api.registerNotifications(
                    PushRegistrationRequest(installationId),
                    login.cookie()
                )
                if (!response.status || response.data != true) {
                    Log.w(TAG, "WebTop rejected notification registration")
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                Log.w(TAG, "Could not register notifications with WebTop", e)
            }
        }
    }

    @SuppressLint("MissingPermission") // areNotificationsEnabled() is false when POST_NOTIFICATIONS is denied.
    override fun onMessageReceived(message: RemoteMessage) {
        val manager = NotificationManagerCompat.from(this)
        if (!manager.areNotificationsEnabled()) return
        val title = message.data["title"] ?: return
        val body = message.data["message"] ?: return

        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                getString(R.string.webtop_notifications),
                NotificationManager.IMPORTANCE_DEFAULT
            )
        )

        val openApp = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_notify_chat)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(openApp)
            .setAutoCancel(true)
            .build()
        manager.notify(message.messageId.hashCode(), notification)
    }
}

private suspend fun Context.notificationLogin(): LoginData? {
    if (!settingsDataStore.data.first().notificationsEnabled ||
        !NotificationManagerCompat.from(this).areNotificationsEnabled()
    ) return null
    return loginDataStore.data.first()?.takeIf { it.token.isNotBlank() }
}

internal suspend fun Context.updateFirebaseNotificationRegistration() {
    registrationMutex.withLock {
        try {
            val messaging = FirebaseMessaging.getInstance()

            val task = if (notificationLogin() != null)
                messaging.register()
            else
                messaging.unregister()

            withContext(NonCancellable) {
                task.await()
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Log.w(TAG, "Could not update Firebase notification registration", e)
        }
    }
}

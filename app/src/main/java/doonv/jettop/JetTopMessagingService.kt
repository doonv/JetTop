package doonv.jettop

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.annotation.StringRes
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.net.toUri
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
import org.json.JSONObject
import java.io.File
import java.io.IOException

private const val TAG = "JetTopFCM"

enum class Channel(val id: String, @param:StringRes val channelName: Int, val importance: Int) {
    Messages("messages", R.string.channel_messages, NotificationManager.IMPORTANCE_HIGH),
    Events("discipline_events", R.string.discipline_events, NotificationManager.IMPORTANCE_HIGH),
    //    Schedule("schedule", R.string.channel_schedule, NotificationManager.IMPORTANCE_HIGH),
//    Grades("grades", R.string.channel_grades, NotificationManager.IMPORTANCE_DEFAULT),
    Other("other", R.string.channel_other, NotificationManager.IMPORTANCE_HIGH),
}

private val registrationMutex = Mutex()

// Firebase may stop the service as soon as the callback returns.
private val registrationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
private const val ACTION_RECEIVE = "com.google.android.c2dm.intent.RECEIVE"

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

    override fun handleIntent(intent: Intent?) {
        // Pushes with gcm.n.e are displayed by Firebase directly,
        // we want to do our own stuff with onMessageReceived, so we remove it.
        if (intent?.action == ACTION_RECEIVE) {
            intent.removeExtra("gcm.n.e")
            intent.removeExtra("gcm.notification.e")
        }
        super.handleIntent(intent)
    }

    @SuppressLint("MissingPermission") // areNotificationsEnabled() is false when POST_NOTIFICATIONS is denied.
    override fun onMessageReceived(message: RemoteMessage) {
        if (BuildConfig.DEV_TOOLS) recordNotification(message.data)
        val manager = NotificationManagerCompat.from(this)
        if (!manager.areNotificationsEnabled()) return
        val title = message.data["title"] ?: return
        val body = message.data["message"] ?: return
        val url = message.data["url"] ?: return
        val code = message.messageId.hashCode()
        val destination = NotificationDestination.parse(url)

        val notificationManager = getSystemService(NotificationManager::class.java)
        Channel.entries.forEach { channel ->
            notificationManager.createNotificationChannel(
                NotificationChannel(
                    channel.id,
                    getString(channel.channelName),
                    channel.importance
                )
            )
        }

        val openApp = PendingIntent.getActivity(
            this, code,
            Intent(this, MainActivity::class.java)
                .setData(url.toUri()),
            PendingIntent.FLAG_IMMUTABLE
        )

        val notification =
            NotificationCompat.Builder(this, destination.channel.id)
                .setSmallIcon(android.R.drawable.stat_notify_chat)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setContentIntent(openApp)
                .setAutoCancel(true)
                .build()
        manager.notify(code, notification)

        if (destination is NotificationDestination.Unknown) recordUnknownUrl(url)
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

private fun Context.recordUnknownUrl(url: String) =
    appendJsonLine("unknown_urls.jsonl", JSONObject().put("url", url))

private fun Context.recordNotification(data: Map<String, String>) =
    appendJsonLine("notifications.jsonl", JSONObject().put("data", JSONObject(data)))

private fun Context.appendJsonLine(fileName: String, entry: JSONObject) {
    val dir = getExternalFilesDir(null) ?: return
    entry.put("receivedAt", System.currentTimeMillis())
    try {
        File(dir, fileName).appendText("$entry\n")
    } catch (e: IOException) {
        Log.w(TAG, "Could not write $fileName", e)
    }
}

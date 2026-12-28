package com.sedsoftware.tackle.push

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.AtomicFile
import androidx.core.app.NotificationCompat
import com.google.android.gms.tasks.Tasks
import com.google.firebase.FirebaseApp
import com.google.firebase.messaging.FirebaseMessaging
import com.russhwolf.settings.Settings
import com.sedsoftware.tackle.BuildConfig
import com.sedsoftware.tackle.MainActivity
import com.sedsoftware.tackle.R
import com.sedsoftware.tackle.compose.ui.notifications.PushPermissionAction
import com.sedsoftware.tackle.network.pushApi
import com.sedsoftware.tackle.settings.SettingsModule
import com.sedsoftware.tackle.settings.SettingsModuleDependencies
import com.sedsoftware.tackle.settings.SharedSettingsFactory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okio.ByteString.Companion.encodeUtf8
import java.io.File
import java.util.concurrent.TimeUnit

internal const val PUSH_TAP = "com.sedsoftware.tackle.OPEN_NOTIFICATIONS"
internal const val PUSH_ID = "installation_id"
internal const val CHANNEL = "mastodon"
private const val NOTIFICATION = 1

internal fun messagingAutoInit(app: Context) = MessagingAutoInit(
    firebaseReady = FirebaseApp.getApps(app).any { it.name == FirebaseApp.DEFAULT_APP_NAME },
    relayOrigin = BuildConfig.PUSH_RELAY,
) { enabled ->
    runCatching { FirebaseMessaging.getInstance().isAutoInitEnabled = enabled }
}

internal class MessagingAutoInit(
    private val firebaseReady: Boolean,
    val relayOrigin: String,
    private val setEnabled: (Boolean) -> Unit,
) {
    val configured = firebaseReady && relayOrigin.isNotBlank()

    fun onStartup() {
        // A previous APK's runtime preference overrides the manifest, even before a login is restored.
        if (!configured) onEnrollmentChanged(false)
    }

    fun onEnrollmentChanged(enrolled: Boolean) {
        if (firebaseReady) setEnabled(configured && enrolled)
    }
}

internal fun createPushManager(app: Context, autoInit: MessagingAutoInit, firebaseDeletionRunning: () -> Boolean): PushManager {
    return PushManager(
        AndroidPushDevice(app, autoInit),
        if (autoInit.configured) RelayClient(autoInit.relayOrigin) else null,
        CoroutineScope(SupervisorJob() + Dispatchers.IO),
        firebaseDeletionRunning,
    )
}

private class AndroidPushDevice(private val app: Context, private val autoInit: MessagingAutoInit) : PushDevice {
    private val notifications = app.getSystemService(NotificationManager::class.java)
    private val file = AtomicFile(File(app.noBackupFilesDir, "webpush.json"))
    private val pending = AtomicFile(File(app.noBackupFilesDir, "webpush-enrolling.json"))
    private val settings = SettingsModule(object : SettingsModuleDependencies {
        override val settings: Settings = SharedSettingsFactory(app)
    }).settings

    override fun login(): PushLogin? {
        val domain = settings.domainNormalized
        val owner = settings.ownId
        val token = settings.token
        if (!domain.startsWith("https://") || owner.isBlank() || token.isBlank()) return null
        val session = "$domain\u0000$owner\u0000$token".encodeUtf8().sha256().hex()
        return PushLogin(session, pushApi(domain, token), settings.vapidPublicKey, settings.standardPush)
    }

    override val deletionPending get() = settings.deletionStep > 0

    override fun stopDelivery() {
        autoInit.onEnrollmentChanged(false)
        notifications.cancel(NOTIFICATION)
    }

    override fun load(): Installation? = runCatching {
        Json.decodeFromString<Installation>(file.readFully().decodeToString())
    }.getOrNull()

    override fun staged(): Revocation? {
        // A missing record is normal. An unreadable record means remote deletion is unconfirmed.
        if (file.baseFile.exists()) return checkNotNull(load()).revocation()
        if (!pending.baseFile.exists()) return null
        return Json.decodeFromString<Revocation>(pending.readFully().decodeToString())
    }

    override fun stage(value: Revocation?) = persist(pending, value)

    override fun save(value: Installation?) {
        persist(file, value)
        if (value == null) notifications.cancel(NOTIFICATION)
        autoInit.onEnrollmentChanged(value != null && !deletionPending)
    }

    private inline fun <reified T : Any> persist(file: AtomicFile, value: T?) {
        if (value == null) {
            file.delete()
            check(!file.baseFile.exists())
        } else {
            val stream = file.startWrite()
            try {
                stream.write(Json.encodeToString(value).encodeToByteArray())
                file.finishWrite(stream)
            } catch (error: Exception) {
                file.failWrite(stream)
                throw error
            }
        }
    }

    override fun permission(): PushPermissionAction = notificationAccess(
        missingRuntimePermission = Build.VERSION.SDK_INT >= 33 &&
            app.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED,
        appEnabled = notifications.areNotificationsEnabled(),
        channelBlocked = Build.VERSION.SDK_INT >= 26 &&
            notifications.getNotificationChannel(CHANNEL)?.importance == NotificationManager.IMPORTANCE_NONE,
    )

    override fun token(): String {
        createChannel()
        return Tasks.await(FirebaseMessaging.getInstance().token, 20, TimeUnit.SECONDS)
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            notifications.createNotificationChannel(
                NotificationChannel(CHANNEL, app.getString(R.string.push_channel), NotificationManager.IMPORTANCE_DEFAULT)
            )
        }
    }

    @Suppress("MissingPermission")
    override fun notifyUser(id: String) {
        if (!permitted()) return
        createChannel()
        val intent = Intent(app, MainActivity::class.java).apply {
            action = PUSH_TAP
            putExtra(PUSH_ID, id)
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val tap = PendingIntent.getActivity(app, 0, intent, PendingIntent.FLAG_CANCEL_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val notification = NotificationCompat.Builder(app, CHANNEL)
            .setSmallIcon(R.drawable.ic_push)
            .setContentTitle(app.getString(R.string.app_name))
            .setContentText(app.getString(R.string.push_message))
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setContentIntent(tap)
            .setAutoCancel(true)
            .build()
        runCatching { notifications.notify(NOTIFICATION, notification) }
    }
}

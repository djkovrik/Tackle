package com.sedsoftware.tackle

import android.content.Context
import com.google.android.gms.tasks.Task
import com.google.firebase.FirebaseApp
import com.google.firebase.installations.FirebaseInstallations
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

internal class FirebaseDeletion(context: Context) {
    val configured = FirebaseApp.getApps(context).any { it.name == FirebaseApp.DEFAULT_APP_NAME }
    private val token = DeletionTask {
        val messaging = FirebaseMessaging.getInstance()
        messaging.isAutoInitEnabled = false
        messaging.deleteToken()
    }
    private val installation = DeletionTask { FirebaseInstallations.getInstance().delete() }
    val running get() = token.running || installation.running

    suspend fun deleteMessagingToken() {
        if (configured) token.await()
    }

    suspend fun deleteInstallation() {
        if (configured) installation.await()
    }
}

// Firebase Tasks cannot be cancelled by the caller. Reattach on timeout instead of issuing a second request.
internal class DeletionTask(private val start: () -> Task<Void>) {
    private var pending: Task<Void>? = null
    val running get() = synchronized(this) { pending?.isComplete == false }

    suspend fun await() = suspendCancellableCoroutine<Unit> { continuation ->
        val task = synchronized(this) {
            pending?.takeUnless { it.isComplete } ?: start().also { pending = it }
        }
        task.addOnCompleteListener({ it.run() }) {
            if (it.isSuccessful) continuation.resume(Unit)
            else continuation.resumeWithException(IllegalStateException("Deletion unconfirmed"))
        }
    }
}

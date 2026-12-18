package com.sedsoftware.tackle.push

import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import com.sedsoftware.tackle.TackleApp
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull

class PushService : FirebaseMessagingService() {
    override fun onMessageReceived(message: RemoteMessage) {
        (application as TackleApp).push.receive(message.data)
    }

    override fun onNewToken(token: String) {
        // FCM invokes this on a worker thread. Keep it alive briefly, then retry on authenticated startup.
        val sync = (application as TackleApp).push.rotate() ?: return
        runBlocking { withTimeoutOrNull(8_000) { sync.join() } }
    }
}

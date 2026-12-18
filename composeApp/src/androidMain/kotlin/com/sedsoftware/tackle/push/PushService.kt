package com.sedsoftware.tackle.push

import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import com.sedsoftware.tackle.TackleApp

class PushService : FirebaseMessagingService() {
    override fun onMessageReceived(message: RemoteMessage) {
        (application as TackleApp).push.receive(message.data)
    }

    override fun onNewToken(token: String) {
        (application as TackleApp).push.rotate()
    }
}

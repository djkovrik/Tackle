package com.sedsoftware.tackle.domain.model

/** [WebPushSubscription](https://docs.joinmastodon.org/entities/WebPushSubscription/) */
data class PushSubscription(
    val id: String,
    val endpoint: String,
    val serverKey: String,
    val standard: Boolean,
    val alerts: Map<String, Boolean>,
    val policy: String?,
) {
    override fun toString(): String = "PushSubscription(redacted)"
}

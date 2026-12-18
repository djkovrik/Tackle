package com.sedsoftware.tackle.domain.api

import com.sedsoftware.tackle.domain.model.PushSubscription

/** One Web Push subscription per OAuth user token with the push scope. */
interface PushApi {
    /** [Legacy key lookup](https://docs.joinmastodon.org/methods/apps/#verify_credentials) for pre-4.3 sessions. */
    suspend fun appVapidPublicKey(): String

    /** [Read the subscription](https://docs.joinmastodon.org/methods/push/#get), or null for HTTP 404. */
    suspend fun get(): PushSubscription?

    /**
     * [Replace the subscription](https://docs.joinmastodon.org/methods/push/#create).
     * Use standard Web Push from Mastodon 4.4, legacy encryption on older servers.
     */
    suspend fun create(
        endpoint: String,
        p256dh: String,
        auth: String,
        standard: Boolean,
        alerts: Map<String, Boolean> = mapOf("mention" to true),
        policy: String = "all",
    ): PushSubscription

    /** [Replace alert types and policy](https://docs.joinmastodon.org/methods/push/#update) without changing keys. */
    suspend fun update(alerts: Map<String, Boolean>, policy: String): PushSubscription

    /** [Remove the subscription](https://docs.joinmastodon.org/methods/push/#delete). */
    suspend fun delete()
}

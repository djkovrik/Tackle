package com.sedsoftware.tackle.domain.api

import com.sedsoftware.tackle.domain.model.AccountPage
import com.sedsoftware.tackle.domain.model.Alert
import com.sedsoftware.tackle.domain.model.AlertPage
import com.sedsoftware.tackle.domain.model.AlertPolicy
import com.sedsoftware.tackle.domain.model.AlertRequest
import com.sedsoftware.tackle.domain.model.AlertRequestPage

/**
 * Requires read:notifications for reads and write:notifications for mutations.
 * Groups, filtering policy and notification requests require Mastodon 4.3+.
 */
interface AlertsApi {
    /**
     * [Groups since 4.3](https://docs.joinmastodon.org/methods/grouped_notifications/#get-grouped)
     * [Individual fallback](https://docs.joinmastodon.org/methods/notifications/#get)
     */
    suspend fun alerts(type: String? = null, maxId: String? = null, grouped: Boolean = true): AlertPage

    /**
     * [Group details](https://docs.joinmastodon.org/methods/grouped_notifications/#get-notification-group)
     * [Individual details](https://docs.joinmastodon.org/methods/notifications/#get-one)
     */
    suspend fun alert(key: String, grouped: Boolean): Alert

    /**
     * [Participants](https://docs.joinmastodon.org/methods/grouped_notifications/#get-group-accounts)
     */
    suspend fun alertAccounts(key: String, maxId: String? = null): AccountPage

    /**
     * [Unread groups](https://docs.joinmastodon.org/methods/grouped_notifications/#unread-group-count)
     * [Unread notices](https://docs.joinmastodon.org/methods/notifications/#unread-count)
     */
    suspend fun unreadAlerts(grouped: Boolean): Int?

    /**
     * [Dismiss group](https://docs.joinmastodon.org/methods/grouped_notifications/#dismiss-group)
     * [Dismiss notification](https://docs.joinmastodon.org/methods/notifications/#dismiss)
     */
    suspend fun dismissAlert(key: String, grouped: Boolean)

    /**
     * [Clear all](https://docs.joinmastodon.org/methods/notifications/#clear)
     */
    suspend fun clearAlerts()

    /**
     * [Read policy](https://docs.joinmastodon.org/methods/notifications/#get-policy)
     */
    suspend fun alertPolicy(): AlertPolicy

    /**
     * [Update policy](https://docs.joinmastodon.org/methods/notifications/#update-the-filtering-policy-for-notifications)
     */
    suspend fun updateAlertPolicy(policy: AlertPolicy): AlertPolicy

    /**
     * [Requests](https://docs.joinmastodon.org/methods/notifications/#get-requests)
     */
    suspend fun alertRequests(maxId: String? = null): AlertRequestPage

    /**
     * [Request details](https://docs.joinmastodon.org/methods/notifications/#get-one-request)
     */
    suspend fun alertRequest(id: String): AlertRequest

    /**
     * [Accept](https://docs.joinmastodon.org/methods/notifications/#accept-request)
     * [Dismiss](https://docs.joinmastodon.org/methods/notifications/#dismiss-request)
     */
    suspend fun respondToAlertRequest(id: String, accept: Boolean)

    /**
     * [Accept selected](https://docs.joinmastodon.org/methods/notifications/#accept-multiple-requests)
     * [Dismiss selected](https://docs.joinmastodon.org/methods/notifications/#dismiss-multiple-requests)
     */
    suspend fun respondToAlertRequests(ids: List<String>, accept: Boolean)

    /**
     * [Check background merge](https://docs.joinmastodon.org/methods/notifications/#requests-merged)
     */
    suspend fun alertRequestsMerged(): Boolean
}

package com.sedsoftware.tackle.notifications

import com.arkivanov.decompose.value.Value
import com.sedsoftware.tackle.domain.model.Account

interface NotificationsTabComponent : FollowRequestsComponent {
    enum class Section { ALERTS, REQUESTS, POLICY, FOLLOW }

    val alerts: AlertsComponent
    val alertRequests: AlertRequestsComponent
    val section: Value<Section>
    fun onSectionClick(section: Section)

    override val model: Value<Model>
    fun onSourceClick(notifications: Boolean)
    fun onAccountClick(id: String)
    fun onDecision(id: String, accept: Boolean)
    fun onAccountBlocked(accountId: String)
    fun onRefresh()
    fun onLoadMore()
    fun onRetry()

    class Confirmation(val id: String)

    data class Model(
        val items: List<Account> = emptyList(),
        val notifications: Boolean = false,
        val loading: Boolean = false,
        val failed: Boolean = false,
        val hasMore: Boolean = false,
        val busyId: String? = null,
        val outcomes: Map<String, Boolean> = emptyMap(),
        val inactive: Set<String> = emptySet(),
        val unverified: Set<String> = emptySet(),
        val revision: Long = 0,
        val confirmation: Confirmation? = null,
        val uncertainId: String? = null,
        val failedId: String? = null,
    )
}

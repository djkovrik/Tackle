package com.sedsoftware.tackle.notifications

import com.arkivanov.decompose.value.Value
import com.sedsoftware.tackle.domain.model.Account

interface NotificationsTabComponent {
    enum class Section { ALERTS, REQUESTS, POLICY, FOLLOW }

    val alerts: AlertsComponent
    val alertRequests: AlertRequestsComponent
    val section: Value<Section>
    fun onSectionClick(section: Section)

    val model: Value<Model>
    fun onSourceClick(notifications: Boolean)
    fun onAccountClick(id: String)
    fun onDecision(id: String, accept: Boolean)
    fun onAccountBlocked(accountId: String)
    fun onRefresh()
    fun onLoadMore()
    fun onRetry()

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
    )
}

package com.sedsoftware.tackle.notifications

import com.arkivanov.decompose.ExperimentalDecomposeApi
import com.arkivanov.decompose.router.items.LazyChildItems
import com.arkivanov.decompose.value.Value
import com.sedsoftware.tackle.domain.model.Account
import com.sedsoftware.tackle.domain.model.Alert
import com.sedsoftware.tackle.domain.model.Status
import com.sedsoftware.tackle.main.StatusComponent

@OptIn(ExperimentalDecomposeApi::class)
@Suppress("TooManyFunctions")
interface AlertsComponent {
    val model: Value<Model>
    val items: LazyChildItems<Alert, Row>

    fun isCurrent(alert: Alert): Boolean = alert in items.value.items
    fun refresh()
    fun onRetry()
    fun onLoadMore()
    fun onTypeClick(type: String?)
    fun onDetailsClick(key: String)
    fun onMoreAccounts()
    fun onAccountClick(id: String)
    fun onFollowRequestClick(key: String)
    fun onDismiss(key: String)
    fun onClear()
    fun onRestored()
    fun onPositionChanged(key: String)
    fun onMarkRead()
    fun refreshAfterSafetyChange()
    fun updateStatus(status: Status)
    fun removeStatus(id: String)

    class ParticipantPage internal constructor(internal val cursor: String)

    data class Row(val status: StatusComponent?)

    data class Model(
        val type: String? = null,
        val unread: Int? = null,
        val loading: Boolean = false,
        val failed: Boolean = false,
        val hasMore: Boolean = false,
        val detailsKey: String? = null,
        val participants: List<Account> = emptyList(),
        val hasMoreAccounts: Boolean = false,
        val participantPage: ParticipantPage? = null,
        val restoreKey: String? = null,
        val positionFailed: Boolean = false,
        val canMarkRead: Boolean = !loading && type == null && restoreKey == null,
    )
}

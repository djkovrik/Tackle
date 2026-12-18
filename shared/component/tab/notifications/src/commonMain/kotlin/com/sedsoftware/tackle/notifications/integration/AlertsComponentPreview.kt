package com.sedsoftware.tackle.notifications.integration

import com.arkivanov.decompose.ExperimentalDecomposeApi
import com.arkivanov.decompose.router.items.LazyChildItems
import com.arkivanov.decompose.value.MutableValue
import com.arkivanov.decompose.value.Value
import com.sedsoftware.tackle.domain.model.Alert
import com.sedsoftware.tackle.domain.model.Status
import com.sedsoftware.tackle.main.integration.StatusComponentPreview
import com.sedsoftware.tackle.notifications.AlertsComponent
import com.sedsoftware.tackle.notifications.AlertsComponent.Model
import com.sedsoftware.tackle.notifications.AlertsComponent.Row

@OptIn(ExperimentalDecomposeApi::class)
class AlertsComponentPreview(initial: Model = Model(), alerts: List<Alert> = emptyList()) : AlertsComponent {
    override val model: Value<Model> = MutableValue(initial)
    override val items: LazyChildItems<Alert, Row> = AlertPreviewItems(
        alerts.associateWith { alert -> Row(alert.status?.let { StatusComponentPreview(it) }) }
    )

    override fun onAccountClick(id: String) = Unit
    override fun onFollowRequestClick(key: String) = Unit
    override fun refresh() = Unit
    override fun refreshAfterSafetyChange() = Unit
    override fun updateStatus(status: Status) = Unit
    override fun removeStatus(id: String) = Unit
    override fun onRetry() = Unit
    override fun onLoadMore() = Unit
    override fun onTypeClick(type: String?) = Unit
    override fun onDetailsClick(key: String) = Unit
    override fun onMoreAccounts() = Unit
    override fun onDismiss(key: String) = Unit
    override fun onClear() = Unit
    override fun onRestored() = Unit
    override fun onPositionChanged(key: String) = Unit
    override fun onMarkRead() = Unit
}

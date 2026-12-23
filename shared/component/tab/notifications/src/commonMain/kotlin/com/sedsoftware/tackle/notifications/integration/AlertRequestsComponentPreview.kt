package com.sedsoftware.tackle.notifications.integration

import com.arkivanov.decompose.value.MutableValue
import com.arkivanov.decompose.value.Value
import com.sedsoftware.tackle.domain.model.AlertPolicy
import com.sedsoftware.tackle.notifications.AlertRequestsComponent
import com.sedsoftware.tackle.notifications.AlertRequestsComponent.Confirmation
import com.sedsoftware.tackle.notifications.AlertRequestsComponent.Model

class AlertRequestsComponentPreview(initial: Model = Model()) : AlertRequestsComponent {
    override val model: Value<Model> = MutableValue(initial)

    override fun onOpen() = Unit
    override fun onRefresh() = Unit
    override fun onLoadMore() = Unit
    override fun onRetry() = Unit
    override fun onPolicyOpen() = Unit
    override fun onPolicyRefresh() = Unit
    override fun onSavePolicy(policy: AlertPolicy) = Unit
    override fun onAccountClick(id: String) = Unit
    override fun onDetailsClick(id: String) = Unit
    override fun onDetailsDismiss() = Unit
    override fun onSelectMode(enabled: Boolean) = Unit
    override fun onConfirm(confirmation: Confirmation) = Unit
    override fun onCancel(confirmation: Confirmation) = Unit
    override fun onToggle(id: String) = Unit
    override fun onDecision(id: String, accept: Boolean) = Unit
    override fun onBatchDecision(accept: Boolean) = Unit
    override fun onAccountBlocked(id: String) = Unit
}

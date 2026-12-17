package com.sedsoftware.tackle.notifications.integration

import com.arkivanov.decompose.value.MutableValue
import com.arkivanov.decompose.value.Value
import com.sedsoftware.tackle.notifications.NotificationsTabComponent
import com.sedsoftware.tackle.notifications.NotificationsTabComponent.Model

class NotificationsTabComponentPreview(initial: Model = Model()) : NotificationsTabComponent {
    override val model: Value<Model> = MutableValue(initial)
    override fun onSourceClick(notifications: Boolean) = Unit
    override fun onAccountClick(id: String) = Unit
    override fun onDecision(id: String, accept: Boolean) = Unit
    override fun onAccountBlocked(accountId: String) = Unit
    override fun onRefresh() = Unit
    override fun onLoadMore() = Unit
    override fun onRetry() = Unit
}

package com.sedsoftware.tackle.notifications.integration

import com.arkivanov.decompose.value.MutableValue
import com.arkivanov.decompose.value.Value
import com.sedsoftware.tackle.notifications.AlertRequestsComponent
import com.sedsoftware.tackle.notifications.AlertsComponent
import com.sedsoftware.tackle.notifications.FollowAction
import com.sedsoftware.tackle.notifications.NotificationsTabComponent
import com.sedsoftware.tackle.notifications.NotificationsTabComponent.Model
import com.sedsoftware.tackle.notifications.NotificationsTabComponent.Section

class NotificationsTabComponentPreview(
    initial: Model = Model(),
    override val alerts: AlertsComponent = AlertsComponentPreview(),
    override val alertRequests: AlertRequestsComponent = AlertRequestsComponentPreview(),
    initialSection: Section = Section.FOLLOW,
) : NotificationsTabComponent {
    override val section: Value<Section> = MutableValue(initialSection)
    override fun onSectionClick(section: Section) = Unit
    override fun onFollow(revision: Long, action: FollowAction) = Unit
    override val model: Value<Model> = MutableValue(initial)
    override fun onSourceClick(notifications: Boolean) = Unit
    override fun onAccountClick(id: String) = Unit
    override fun onDecision(id: String, accept: Boolean) = Unit
    override fun onAccountBlocked(accountId: String) = Unit
    override fun onRefresh() = Unit
    override fun onLoadMore() = Unit
    override fun onRetry() = Unit
}

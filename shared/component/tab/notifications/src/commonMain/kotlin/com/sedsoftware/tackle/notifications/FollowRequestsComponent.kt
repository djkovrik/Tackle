package com.sedsoftware.tackle.notifications

import com.arkivanov.decompose.value.Value
import com.sedsoftware.tackle.notifications.NotificationsTabComponent.Confirmation
import com.sedsoftware.tackle.notifications.NotificationsTabComponent.Model

interface FollowRequestsComponent {
    val model: Value<Model>
    fun onFollow(revision: Long, action: FollowAction)
}

interface ProfileFollowRequestsComponent : FollowRequestsComponent {
    val open: Value<Boolean>
    fun onOpen()
    fun onAccountBlocked(id: String)
}

sealed interface FollowAction {
    data class Source(val notifications: Boolean) : FollowAction
    data class Profile(val id: String) : FollowAction
    data class Decide(val id: String, val accept: Boolean) : FollowAction
    data class Confirm(val prompt: Confirmation) : FollowAction
    data class Cancel(val prompt: Confirmation) : FollowAction
    data object Back : FollowAction
    data object Refresh : FollowAction
    data object More : FollowAction
    data object Retry : FollowAction
}

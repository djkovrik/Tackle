package com.sedsoftware.tackle.main

import com.sedsoftware.tackle.domain.model.AccountCollection
import com.arkivanov.decompose.router.stack.ChildStack
import com.arkivanov.decompose.value.MutableValue
import com.arkivanov.decompose.value.Value
import com.sedsoftware.tackle.domain.model.Status
import com.sedsoftware.tackle.explore.ExploreTabComponent
import com.sedsoftware.tackle.home.HomeTabComponent
import com.sedsoftware.tackle.main.model.MainScreenTab
import com.sedsoftware.tackle.notifications.NotificationsTabComponent
import com.sedsoftware.tackle.notifications.ProfileFollowRequestsComponent
import com.sedsoftware.tackle.profile.ProfileTabComponent
import com.sedsoftware.tackle.publications.PublicationsTabComponent

interface MainComponent {

    val childStack: Value<ChildStack<*, Child>>

    fun onTabClick(tab: MainScreenTab)
    fun openPushNotifications()
    fun onCollectionChanged(id: String, collection: AccountCollection?)
    fun onAccountBlocked(accountId: String)
    fun reloadHomeAfterListChange()
    fun refreshAfterSafetyChange()
    fun removeStatus(statusId: String)
    fun updateStatus(status: Status)
    fun showCreatedStatus(status: Status)

    sealed class Child {
        class HomeTab(val component: HomeTabComponent) : Child() {
            private val requests = MutableValue(0L)
            val reselections: Value<Long> = requests

            internal fun reselect() {
                requests.value += 1
            }
        }

        class ExploreTab(val component: ExploreTabComponent) : Child()
        class PublicationsTab(val component: PublicationsTabComponent) : Child()
        class NotificationsTab(val component: NotificationsTabComponent) : Child()
        class ProfileTab(
            val component: ProfileTabComponent,
            val followRequests: ProfileFollowRequestsComponent? = null,
        ) : Child()
    }
}

package com.sedsoftware.tackle.main.integration

import com.sedsoftware.tackle.domain.model.AccountCollection
import com.arkivanov.decompose.Child
import com.arkivanov.decompose.router.stack.ChildStack
import com.arkivanov.decompose.value.MutableValue
import com.arkivanov.decompose.value.Value
import com.sedsoftware.tackle.domain.model.Status
import com.sedsoftware.tackle.main.MainComponent
import com.sedsoftware.tackle.main.model.MainScreenTab

class MainComponentPreview(child: MainComponent.Child) : MainComponent {
    override val childStack: Value<ChildStack<*, MainComponent.Child>> =
        MutableValue(ChildStack(active = Child.Created(configuration = Unit, instance = child)))

    override fun onTabClick(tab: MainScreenTab) = Unit
    override fun openPushNotifications() = Unit
    override fun onCollectionChanged(id: String, collection: AccountCollection?) = Unit
    override fun onAccountBlocked(accountId: String) = Unit
    override fun reloadHomeAfterListChange() = Unit
    override fun refreshAfterSafetyChange() = Unit
    override fun removeStatus(statusId: String) = Unit
    override fun updateStatus(status: Status) = Unit
    override fun showCreatedStatus(status: Status) = Unit
}

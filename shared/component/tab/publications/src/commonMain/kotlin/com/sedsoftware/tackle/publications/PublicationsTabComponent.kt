package com.sedsoftware.tackle.publications

import com.arkivanov.decompose.router.stack.ChildStack
import com.arkivanov.decompose.value.Value
import com.sedsoftware.tackle.statuslist.StatusListComponent

interface PublicationsTabComponent {

    val childStack: Value<ChildStack<*, Child>>

    fun onAllTabClick()
    fun onLocalTabClick()
    fun onRemoteTabClick()
    fun onTrendingPostsClick()

    sealed class Child(val component: StatusListComponent) {
        class AllTimeline(component: StatusListComponent) : Child(component)
        class LocalTimeline(component: StatusListComponent) : Child(component)
        class RemoteTimeline(component: StatusListComponent) : Child(component)
    }
}

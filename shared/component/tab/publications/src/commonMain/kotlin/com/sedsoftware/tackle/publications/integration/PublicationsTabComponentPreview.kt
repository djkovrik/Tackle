package com.sedsoftware.tackle.publications.integration

import com.arkivanov.decompose.Child
import com.arkivanov.decompose.router.stack.ChildStack
import com.arkivanov.decompose.value.MutableValue
import com.arkivanov.decompose.value.Value
import com.sedsoftware.tackle.domain.model.Status
import com.sedsoftware.tackle.domain.model.type.Timeline
import com.sedsoftware.tackle.publications.PublicationsTabComponent
import com.sedsoftware.tackle.statuslist.PublicFeedRestriction
import com.sedsoftware.tackle.statuslist.integration.StatusListComponentPreview

class PublicationsTabComponentPreview(
    statuses: List<Status> = emptyList(),
    local: Boolean? = null,
    emptyPlaceholderVisible: Boolean = false,
    failed: Boolean = false,
    publicFeedRestriction: PublicFeedRestriction? = null,
) : PublicationsTabComponent {

    private val list = StatusListComponentPreview(
        statuses = statuses,
        timeline = Timeline.Public(local = local == true, remote = local == false),
        emptyPlaceholderVisible = emptyPlaceholderVisible,
        publicFeedRestriction = publicFeedRestriction,
        failed = failed,
    )

    override val childStack: Value<ChildStack<*, PublicationsTabComponent.Child>> =
        MutableValue(
            ChildStack(
                active = Child.Created(
                    configuration = "0",
                    instance = when (local) {
                        null -> PublicationsTabComponent.Child.AllTimeline(list)
                        true -> PublicationsTabComponent.Child.LocalTimeline(list)
                        false -> PublicationsTabComponent.Child.RemoteTimeline(list)
                    }
                )
            )
        )

    override fun onAllTabClick() = Unit
    override fun onLocalTabClick() = Unit
    override fun onTrendingPostsClick() = Unit
    override fun onRemoteTabClick() = Unit
}

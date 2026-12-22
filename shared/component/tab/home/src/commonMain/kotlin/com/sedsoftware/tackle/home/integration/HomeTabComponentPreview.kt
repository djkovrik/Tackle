package com.sedsoftware.tackle.home.integration

import com.sedsoftware.tackle.domain.model.Status
import com.sedsoftware.tackle.home.HomeTabComponent
import com.sedsoftware.tackle.statuslist.StatusListComponent
import com.sedsoftware.tackle.statuslist.integration.StatusListComponentPreview

class HomeTabComponentPreview(statuses: List<Status>, positionFailed: Boolean = false) : HomeTabComponent {

    override val homeTimeline: StatusListComponent =
        StatusListComponentPreview(statuses, positionFailed = positionFailed)

    override fun onFindPeopleClick() = Unit
    override fun onNewPostClick() = Unit
    override fun onFavouritesClick() = Unit
    override fun onInboxClick() = Unit
    override fun onInstanceClick() = Unit
    override fun onListsClick() = Unit
    override fun onBookmarksClick() = Unit
    override fun onScheduledPostsClick() = Unit
    override fun showCreatedStatus(status: Status) = Unit
}

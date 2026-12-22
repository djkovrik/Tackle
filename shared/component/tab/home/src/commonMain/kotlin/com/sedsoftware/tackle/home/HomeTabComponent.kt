package com.sedsoftware.tackle.home

import com.sedsoftware.tackle.domain.model.Status
import com.sedsoftware.tackle.statuslist.StatusListComponent

interface HomeTabComponent {
    val homeTimeline: StatusListComponent

    fun onFindPeopleClick()
    fun onNewPostClick()
    fun onFavouritesClick()
    fun onInboxClick()
    fun onInstanceClick()
    fun onListsClick()
    fun onBookmarksClick()
    fun onScheduledPostsClick()
    fun showCreatedStatus(status: Status)
}

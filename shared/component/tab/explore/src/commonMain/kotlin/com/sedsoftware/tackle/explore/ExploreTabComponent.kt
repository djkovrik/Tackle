package com.sedsoftware.tackle.explore

import com.arkivanov.essenty.backhandler.BackHandlerOwner
import com.sedsoftware.tackle.discover.discovery.DiscoveryComponent
import com.sedsoftware.tackle.search.SearchComponent

interface ExploreTabComponent : BackHandlerOwner {
    val discovery: DiscoveryComponent
    val search: SearchComponent
}

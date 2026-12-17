package com.sedsoftware.tackle.explore

import com.sedsoftware.tackle.discover.discovery.DiscoveryComponent
import com.sedsoftware.tackle.search.SearchComponent

interface ExploreTabComponent {
    val discovery: DiscoveryComponent
    val search: SearchComponent
}

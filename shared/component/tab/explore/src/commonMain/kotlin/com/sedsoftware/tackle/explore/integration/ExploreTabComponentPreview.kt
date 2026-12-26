package com.sedsoftware.tackle.explore.integration

import com.arkivanov.essenty.backhandler.BackDispatcher
import com.sedsoftware.tackle.discover.discovery.DiscoveryComponent
import com.sedsoftware.tackle.discover.discovery.integration.DiscoveryComponentPreview
import com.sedsoftware.tackle.explore.ExploreTabComponent
import com.sedsoftware.tackle.search.SearchComponent
import com.sedsoftware.tackle.search.integration.SearchComponentPreview

class ExploreTabComponentPreview(
    model: SearchComponent.Model = SearchComponent.Model(),
    override val discovery: DiscoveryComponent = DiscoveryComponentPreview(),
) : ExploreTabComponent {
    override val backHandler = BackDispatcher()
    override val search: SearchComponent = SearchComponentPreview(model)
}

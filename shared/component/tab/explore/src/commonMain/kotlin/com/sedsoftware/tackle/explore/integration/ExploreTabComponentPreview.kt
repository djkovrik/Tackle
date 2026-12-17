package com.sedsoftware.tackle.explore.integration

import com.sedsoftware.tackle.explore.ExploreTabComponent
import com.sedsoftware.tackle.search.SearchComponent
import com.sedsoftware.tackle.search.integration.SearchComponentPreview

class ExploreTabComponentPreview(model: SearchComponent.Model = SearchComponent.Model()) : ExploreTabComponent {
    override val search: SearchComponent = SearchComponentPreview(model)
}

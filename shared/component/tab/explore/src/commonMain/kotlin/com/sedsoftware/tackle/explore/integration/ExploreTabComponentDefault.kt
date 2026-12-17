package com.sedsoftware.tackle.explore.integration

import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.childContext
import com.arkivanov.mvikotlin.core.store.StoreFactory
import com.sedsoftware.tackle.domain.ComponentOutput
import com.sedsoftware.tackle.domain.api.TackleDispatchers
import com.sedsoftware.tackle.explore.ExploreTabComponent
import com.sedsoftware.tackle.search.SearchApi
import com.sedsoftware.tackle.search.SearchComponent
import com.sedsoftware.tackle.search.integration.SearchComponentDefault

class ExploreTabComponentDefault(
    componentContext: ComponentContext,
    storeFactory: StoreFactory,
    api: SearchApi,
    dispatchers: TackleDispatchers,
    output: (ComponentOutput) -> Unit,
) : ExploreTabComponent, ComponentContext by componentContext {

    override val search: SearchComponent = SearchComponentDefault(
        componentContext = childContext("Explore search"),
        storeFactory = storeFactory,
        api = api,
        dispatchers = dispatchers,
        output = output,
    )
}

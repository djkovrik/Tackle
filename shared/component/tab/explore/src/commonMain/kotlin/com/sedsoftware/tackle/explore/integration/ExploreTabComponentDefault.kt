package com.sedsoftware.tackle.explore.integration

import com.sedsoftware.tackle.discover.discovery.domain.DiscoveryPrivacy
import com.sedsoftware.tackle.discover.discovery.DiscoveryComponent
import com.sedsoftware.tackle.discover.discovery.integration.DiscoveryComponentDefault
import com.sedsoftware.tackle.discover.collections.CollectionsComponent
import com.sedsoftware.tackle.domain.api.DiscoveryApi
import com.arkivanov.essenty.lifecycle.doOnDestroy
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
    discoveryApi: DiscoveryApi,
    apiVersion: suspend () -> Int?,
    dispatchers: TackleDispatchers,
    searchSessionActive: () -> Boolean = { true },
    initialSection: DiscoveryComponent.Section = DiscoveryComponent.Section.Tags,
    privacy: DiscoveryPrivacy = DiscoveryPrivacy(),
    output: (ComponentOutput) -> Unit,
) : ExploreTabComponent, ComponentContext by componentContext {

    override val discovery: DiscoveryComponent = DiscoveryComponentDefault(
        componentContext = childContext("Explore discovery"),
        api = discoveryApi,
        privacy = privacy,
        initialSection = initialSection,
        mastodonApiVersion = apiVersion,
        dispatcher = dispatchers.main,
        sessionActive = searchSessionActive,
        output = output,
    )

    override val search: SearchComponent = SearchComponentDefault(
        componentContext = childContext("Explore search"),
        storeFactory = storeFactory,
        api = api,
        sessionActive = searchSessionActive,
        supportsCollections = { CollectionsComponent.supported(apiVersion()) },
        dispatchers = dispatchers,
        output = output,
    )

    init {
        val subscription = search.model.subscribe {
            if (it.query.isNotBlank()) {
                discovery.editor.value?.cancel()
                discovery.onCloseLink()
            }
        }
        lifecycle.doOnDestroy { subscription.cancel() }
    }
}

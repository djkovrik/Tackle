package com.sedsoftware.tackle.publications.integration

import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.router.stack.ChildStack
import com.arkivanov.decompose.router.stack.StackNavigation
import com.arkivanov.decompose.router.stack.bringToFront
import com.arkivanov.decompose.router.stack.childStack
import com.arkivanov.decompose.value.Value
import com.arkivanov.essenty.lifecycle.Lifecycle
import com.arkivanov.mvikotlin.core.store.StoreFactory
import com.sedsoftware.tackle.domain.ComponentOutput
import com.sedsoftware.tackle.domain.api.TackleDispatchers
import com.sedsoftware.tackle.domain.model.type.Timeline
import com.sedsoftware.tackle.publications.PublicationsTabComponent
import com.sedsoftware.tackle.publications.PublicationsTabComponent.Child
import com.sedsoftware.tackle.main.StatusComponentGateways
import com.sedsoftware.tackle.statuslist.PublicFeedRestriction
import com.sedsoftware.tackle.statuslist.integration.StatusListComponentDefault
import kotlinx.serialization.Serializable

class PublicationsTabComponentDefault(
    private val componentContext: ComponentContext,
    private val storeFactory: StoreFactory,
    private val api: StatusComponentGateways.Api,
    private val settings: StatusComponentGateways.Settings,
    private val tools: StatusComponentGateways.Tools,
    private val dispatchers: TackleDispatchers,
    private val sessionActive: () -> Boolean,
    private val openTrendingPosts: () -> Unit,
    private val output: (ComponentOutput) -> Unit,
) : PublicationsTabComponent, ComponentContext by componentContext {

    private val navigation: StackNavigation<Config> = StackNavigation()

    private val stack: Value<ChildStack<Config, Child>> =
        childStack(
            source = navigation,
            serializer = Config.serializer(),
            initialConfiguration = Config.AllTimeline,
            handleBackButton = false,
            childFactory = ::createChild,
        )

    override val childStack: Value<ChildStack<*, Child>> = stack

    private fun active() = lifecycle.state == Lifecycle.State.RESUMED && sessionActive()

    override fun onTrendingPostsClick() {
        val list = stack.value.active.instance.component
        if (active() && list.model.value.publicFeedRestriction?.scope == PublicFeedRestriction.Scope.ALL) {
            openTrendingPosts()
        }
    }

    override fun onAllTabClick() {
        if (active()) navigation.bringToFront(Config.AllTimeline)
    }

    override fun onLocalTabClick() {
        if (active()) navigation.bringToFront(Config.LocalTimeline)
    }

    override fun onRemoteTabClick() {
        if (active()) navigation.bringToFront(Config.RemoteTimeline)
    }

    private fun createChild(config: Config, componentContext: ComponentContext): Child {
        val list = StatusListComponentDefault(
            componentContext = componentContext,
            storeFactory = storeFactory,
            api = api,
            settings = settings,
            tools = tools,
            dispatchers = dispatchers,
            output = output,
            onBackClicked = {},
            timeline = Timeline.Public(local = config == Config.LocalTimeline, remote = config == Config.RemoteTimeline),
        )
        return when (config) {
            Config.AllTimeline -> Child.AllTimeline(list)
            Config.LocalTimeline -> Child.LocalTimeline(list)
            Config.RemoteTimeline -> Child.RemoteTimeline(list)
        }
    }

    @Serializable
    private sealed interface Config {

        @Serializable
        data object AllTimeline : Config

        @Serializable
        data object LocalTimeline : Config

        @Serializable
        data object RemoteTimeline : Config
    }
}

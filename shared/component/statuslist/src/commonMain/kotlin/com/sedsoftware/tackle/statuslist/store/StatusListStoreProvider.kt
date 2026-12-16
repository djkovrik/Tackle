package com.sedsoftware.tackle.statuslist.store

import com.arkivanov.mvikotlin.core.store.Store
import com.arkivanov.mvikotlin.core.store.StoreFactory
import com.arkivanov.mvikotlin.extensions.coroutines.coroutineBootstrapper
import com.arkivanov.mvikotlin.extensions.coroutines.coroutineExecutorFactory
import com.sedsoftware.tackle.domain.StoreCreate
import com.sedsoftware.tackle.domain.model.Status
import com.sedsoftware.tackle.domain.model.StatusPage
import com.sedsoftware.tackle.domain.model.type.Timeline
import com.sedsoftware.tackle.statuslist.domain.StatusListManager
import com.sedsoftware.tackle.statuslist.store.StatusListStore.Intent
import com.sedsoftware.tackle.statuslist.store.StatusListStore.Label
import com.sedsoftware.tackle.statuslist.store.StatusListStore.State
import com.sedsoftware.tackle.utils.extension.unwrap
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.coroutines.CoroutineContext

internal class StatusListStoreProvider(
    private val storeFactory: StoreFactory,
    private val manager: StatusListManager,
    private val mainContext: CoroutineContext,
    private val ioContext: CoroutineContext,
    private val timeline: Timeline,
) {

    @StoreCreate
    fun create(autoInit: Boolean = true): StatusListStore =
        object : StatusListStore, Store<Intent, State, Label> by storeFactory.create<Intent, Action, Msg, State, Label>(
            name = "StatusListStore_$timeline",
            initialState = State(timeline),
            autoInit = autoInit,
            bootstrapper = coroutineBootstrapper(mainContext) {
                dispatch(Action.LoadNextTimelinePage(forceRefresh = true))
            },
            executorFactory = coroutineExecutorFactory(mainContext) {
                onAction<Action.LoadNextTimelinePage> { action ->
                    val maxId = if (action.forceRefresh) null else state().nextMaxId
                    dispatch(Msg.TimelinePageLoadingStarted(action.forceRefresh))
                    launch {
                        unwrap(
                            result = withContext(ioContext) { manager.loadStatusList(DEFAULT_PAGE_SIZE, maxId) },
                            onSuccess = { page: StatusPage ->
                                dispatch(Msg.TimelinePageLoaded(page, action.forceRefresh))
                            },
                            onError = { throwable: Throwable ->
                                dispatch(Msg.TimelinePageLoadingFailed)
                                publish(Label.ErrorCaught(throwable))
                            },
                        )
                    }
                }

                onIntent<Intent.OnPullToRefreshCalled> {
                    if (!state().isLoading) {
                        forward(Action.LoadNextTimelinePage(forceRefresh = true))
                    }
                }

                onIntent<Intent.OnLoadMoreRequested> {
                    if (state().hasMoreItems && !state().isLoading) {
                        forward(Action.LoadNextTimelinePage(forceRefresh = false))
                    }
                }

                onIntent<Intent.StatusDeleted> {
                    dispatch(Msg.StatusDeleted(it.statusId))
                }

                onIntent<Intent.StatusCreated> {
                    dispatch(Msg.NewStatusCreated(it.status))
                }
            },
            reducer = { msg ->
                when (msg) {
                    is Msg.TimelinePageLoadingStarted -> copy(
                        initialProgressVisible = items.isEmpty() || msg.forcedRefresh,
                        loadMoreProgressVisible = items.isNotEmpty() && !msg.forcedRefresh,
                    )

                    is Msg.TimelinePageLoaded -> {
                        val updated = if (msg.forcedRefresh) msg.page.items else (items + msg.page.items).distinctBy { it.id }
                        copy(
                            initialProgressVisible = false,
                            loadMoreProgressVisible = false,
                            emptyPlaceholderVisible = updated.isEmpty(),
                            items = updated,
                            nextMaxId = msg.page.nextMaxId?.takeUnless { !msg.forcedRefresh && it == nextMaxId },
                            pageRevision = pageRevision + 1,
                        )
                    }

                    is Msg.TimelinePageLoadingFailed -> copy(
                        initialProgressVisible = false,
                        loadMoreProgressVisible = false,
                    )

                    is Msg.StatusDeleted -> copy(
                        items = items.filterNot { it.id == msg.statusId || it.reblog?.id == msg.statusId },
                    )

                    is Msg.NewStatusCreated -> copy(
                        items = listOf(msg.status) + items,
                    )
                }
            }
        ) {}

    private sealed interface Action {
        data class LoadNextTimelinePage(val forceRefresh: Boolean) : Action
    }

    private sealed interface Msg {
        data class TimelinePageLoadingStarted(val forcedRefresh: Boolean) : Msg
        data class TimelinePageLoaded(val page: StatusPage, val forcedRefresh: Boolean) : Msg
        data object TimelinePageLoadingFailed : Msg
        data class StatusDeleted(val statusId: String) : Msg
        data class NewStatusCreated(val status: Status) : Msg
    }

    companion object {
        const val DEFAULT_PAGE_SIZE = 25
    }
}

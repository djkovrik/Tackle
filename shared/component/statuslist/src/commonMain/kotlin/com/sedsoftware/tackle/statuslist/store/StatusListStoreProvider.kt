package com.sedsoftware.tackle.statuslist.store

import com.arkivanov.mvikotlin.core.store.Store
import com.arkivanov.mvikotlin.core.store.StoreFactory
import com.arkivanov.mvikotlin.extensions.coroutines.coroutineBootstrapper
import com.arkivanov.mvikotlin.extensions.coroutines.coroutineExecutorFactory
import com.sedsoftware.tackle.domain.StoreCreate
import com.sedsoftware.tackle.domain.model.Status
import com.sedsoftware.tackle.domain.model.StatusPage
import com.sedsoftware.tackle.domain.model.filterContext
import com.sedsoftware.tackle.domain.model.isHiddenIn
import com.sedsoftware.tackle.domain.model.type.Timeline
import com.sedsoftware.tackle.main.model.withUpdatedStatus
import com.sedsoftware.tackle.statuslist.domain.StatusListManager
import com.sedsoftware.tackle.statuslist.store.StatusListStore.Intent
import com.sedsoftware.tackle.statuslist.store.StatusListStore.Label
import com.sedsoftware.tackle.statuslist.store.StatusListStore.Request
import com.sedsoftware.tackle.statuslist.store.StatusListStore.State
import com.sedsoftware.tackle.utils.extension.unwrap
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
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
                var pageJob: Job? = null
                onIntent<Intent.SafetyChanged> {
                    pageJob?.cancel()
                    dispatch(Msg.Reset)
                    forward(Action.LoadNextTimelinePage(forceRefresh = true))
                }

                onAction<Action.LoadNextTimelinePage> { action ->
                    val maxId = if (action.forceRefresh) null else state().nextMaxId
                    dispatch(Msg.TimelinePageLoadingStarted(action.forceRefresh))
                    pageJob = launch {
                        val result = withContext(ioContext) { manager.loadStatusList(DEFAULT_PAGE_SIZE, maxId) }
                        ensureActive()
                        unwrap(
                            result = result,
                            onSuccess = { page: StatusPage ->
                                dispatch(Msg.TimelinePageLoaded(page, action.forceRefresh))
                            },
                            onError = { throwable: Throwable ->
                                dispatch(Msg.TimelinePageLoadingFailed(if (action.forceRefresh) Request.REFRESH else Request.APPEND))
                                publish(Label.ErrorCaught(throwable))
                            },
                        )
                    }
                }

                onIntent<Intent.Retry> {
                    state().failedRequest?.let { forward(Action.LoadNextTimelinePage(forceRefresh = it == Request.REFRESH)) }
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

                onIntent<Intent.StatusUpdated> {
                    dispatch(Msg.StatusUpdated(it.status))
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
                    Msg.Reset -> State(timeline = timeline, pageRevision = pageRevision)

                    is Msg.TimelinePageLoadingStarted -> copy(
                        failedRequest = null,
                        initialProgressVisible = items.isEmpty() || msg.forcedRefresh,
                        loadMoreProgressVisible = items.isNotEmpty() && !msg.forcedRefresh,
                    )

                    is Msg.TimelinePageLoaded -> {
                        val incoming = editsDuringLoad.values.fold(msg.page.items) { rows, edit -> rows.withUpdatedStatus(edit) }
                            .filterNot { it.isHiddenIn(timeline.filterContext) }
                        val updated = if (msg.forcedRefresh) incoming else (items + incoming).distinctBy { it.id }
                        copy(
                            editsDuringLoad = emptyMap(),
                            initialProgressVisible = false,
                            loadMoreProgressVisible = false,
                            emptyPlaceholderVisible = updated.isEmpty(),
                            items = updated,
                            nextMaxId = msg.page.nextMaxId?.takeUnless { !msg.forcedRefresh && it == nextMaxId },
                            pageRevision = pageRevision + 1,
                        )
                    }

                    is Msg.TimelinePageLoadingFailed -> copy(
                        failedRequest = msg.request,
                        editsDuringLoad = emptyMap(),
                        initialProgressVisible = false,
                        loadMoreProgressVisible = false,
                    )

                    is Msg.StatusUpdated -> {
                        val visible = items.withUpdatedStatus(msg.status).filterNot { it.isHiddenIn(timeline.filterContext) }
                        copy(
                            items = visible,
                            emptyPlaceholderVisible = visible.isEmpty() && (items.isNotEmpty() || emptyPlaceholderVisible),
                            editsDuringLoad = if (isLoading) editsDuringLoad + (msg.status.id to msg.status) else emptyMap(),
                        )
                    }

                    is Msg.StatusDeleted -> {
                        val remaining = items.filterNot { it.id == msg.statusId || it.reblog?.id == msg.statusId }
                        copy(
                            items = remaining,
                            emptyPlaceholderVisible = remaining.isEmpty() && (items.isNotEmpty() || emptyPlaceholderVisible),
                        )
                    }

                    is Msg.NewStatusCreated -> {
                        if (msg.status.isHiddenIn(timeline.filterContext)) this
                        else copy(items = listOf(msg.status) + items, emptyPlaceholderVisible = false)
                    }
                }
            }
        ) {}

    private sealed interface Action {
        data class LoadNextTimelinePage(val forceRefresh: Boolean) : Action
    }

    private sealed interface Msg {
        data object Reset : Msg
        data class TimelinePageLoadingStarted(val forcedRefresh: Boolean) : Msg
        data class TimelinePageLoaded(val page: StatusPage, val forcedRefresh: Boolean) : Msg
        data class TimelinePageLoadingFailed(val request: Request) : Msg
        data class StatusUpdated(val status: Status) : Msg
        data class StatusDeleted(val statusId: String) : Msg
        data class NewStatusCreated(val status: Status) : Msg
    }

    companion object {
        const val DEFAULT_PAGE_SIZE = 25
    }
}

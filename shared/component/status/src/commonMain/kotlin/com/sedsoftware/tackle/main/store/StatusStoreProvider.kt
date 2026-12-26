package com.sedsoftware.tackle.main.store

import com.sedsoftware.tackle.main.domain.REJECTED
import com.sedsoftware.tackle.main.domain.Deletion
import com.sedsoftware.tackle.main.domain.DeletionRequest
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import com.arkivanov.mvikotlin.core.store.Store
import com.arkivanov.mvikotlin.core.store.StoreFactory
import com.arkivanov.mvikotlin.extensions.coroutines.CoroutineExecutorScope
import com.arkivanov.mvikotlin.extensions.coroutines.coroutineBootstrapper
import com.arkivanov.mvikotlin.extensions.coroutines.coroutineExecutorFactory
import com.sedsoftware.tackle.domain.StoreCreate
import com.sedsoftware.tackle.domain.TackleException
import com.sedsoftware.tackle.domain.model.Poll
import com.sedsoftware.tackle.domain.model.Status
import com.sedsoftware.tackle.domain.model.Translation
import com.sedsoftware.tackle.domain.model.type.FilterAction
import com.sedsoftware.tackle.main.StatusComponent.DeleteConfirmation
import com.sedsoftware.tackle.main.domain.StatusManager
import com.sedsoftware.tackle.main.domain.hasSameChoices
import com.sedsoftware.tackle.main.model.StatusContextAction
import com.sedsoftware.tackle.main.store.StatusStore.Intent
import com.sedsoftware.tackle.main.store.StatusStore.Label
import com.sedsoftware.tackle.main.store.StatusStore.State
import com.sedsoftware.tackle.utils.extension.unwrap
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.coroutines.CoroutineContext


private fun Int.afterToggle(active: Boolean): Int =
    (toLong() + if (active) 1 else -1).coerceIn(0L, Int.MAX_VALUE.toLong()).toInt()

internal class StatusStoreProvider(
    private val storeFactory: StoreFactory,
    private val manager: StatusManager,
    private val mainContext: CoroutineContext,
    private val ioContext: CoroutineContext,
    private val status: Status,
    private val extendedInfo: Boolean,
    private val isOwn: Boolean,
) {
    private val polls = manager.polls

    private suspend fun <T> sessionCall(call: suspend () -> T): T {
        val session = manager.session
        val request = session.requestContext((status.reblog ?: status).id)
        val result = withContext(ioContext + request) {
            if (!session.isCurrent()) throw kotlinx.coroutines.CancellationException("Expired status session")
            call()
        }
        if (!session.isCurrent()) throw kotlinx.coroutines.CancellationException("Expired status session")
        return result
    }

    @StoreCreate
    fun create(autoInit: Boolean = true): StatusStore =
        object : StatusStore, Store<Intent, State, Label> by storeFactory.create<Intent, Action, Msg, State, Label>(
            name = "StatusStore_${status.id}",
            initialState = State(
                baseStatus = status,
                extendedInfo = extendedInfo,
                isOwn = isOwn,
            ),
            autoInit = autoInit,
            bootstrapper = coroutineBootstrapper(mainContext) {
                if (isOwn) dispatch(Action.ObserveDeletion)
                dispatch(Action.RefreshContextMenu)
                if ((status.reblog ?: status).poll != null) dispatch(Action.ObservePoll)
            },
            executorFactory = coroutineExecutorFactory(mainContext) {
                val pending = mutableSetOf<Intent>()
                var confirmedChange = false
                var menuRevision = 0L
                var deleted = false
                var confirmedPoll = (status.reblog ?: status).poll

                // Replacing a row destroys its store. Never send an optimistic toggle or a draft vote to the parent.
                fun CoroutineExecutorScope<State, Msg, Action, Label>.settle(intent: Intent) {
                    pending.remove(intent)
                    if (!deleted && pending.isEmpty() && confirmedChange) {
                        confirmedChange = false
                        publish(Label.SavedStatusChanged(targetStatus.copy(poll = confirmedPoll)))
                    }
                }

                onAction<Action.ObserveDeletion> {
                    val id = targetStatus.id
                    launch {
                        manager.session.deletions.map { it[id] }.distinctUntilChanged().collect { change ->
                            if (change != null) dispatch(Msg.DeletionChanged(change))
                        }
                    }
                }

                onAction<Action.ObservePoll> {
                    confirmedPoll?.let(polls::confirm)
                    launch {
                        polls.changes.collect {
                            val current = targetStatus.poll ?: return@collect
                            val resolved = polls.resolve(current)
                            if (!state().pollInProgress && resolved != current) {
                                if (resolved.voted) confirmedPoll = resolved
                                dispatch(Msg.PollUpdated(resolved, false))
                            }
                        }
                    }
                }

                onAction<Action.RefreshContextMenu> {
                    val revision = ++menuRevision
                    launch {
                        val snapshot = state()
                        val post = targetStatus

                        unwrap(
                            result = sessionCall {
                                manager.buildContextActions(post, isOwn, snapshot.translationDisplayed, snapshot.menuVisible)
                            },
                            onSuccess = {
                                if (revision == menuRevision && targetStatus == post &&
                                    state().translationDisplayed == snapshot.translationDisplayed
                                ) {
                                    dispatch(Msg.MenuRefreshed(it))
                                }
                            },
                            onError = { publish(Label.ErrorCaught(it)) },
                        )
                    }
                }

                onIntent<Intent.OnDeleteClicked> {
                    val snapshot = state()
                    val unavailable = deleted || snapshot.deleting || snapshot.deleteConfirmation != null
                    if (unavailable || !isOwn || !manager.session.isCurrent()) return@onIntent
                    if (StatusContextAction.DELETE !in snapshot.menuActions || targetStatus.id.isBlank()) return@onIntent
                    dispatch(Msg.DeleteRequested(DeleteConfirmation(targetStatus.id)))
                }

                onIntent<Intent.DeleteDecision> { intent ->
                    if (state().deleteConfirmation !== intent.confirmation) return@onIntent
                    val statusId = intent.confirmation.originalId
                    val authorized = intent.confirmed && statusId == targetStatus.id && isOwn
                    if (!authorized) {
                        dispatch(Msg.DeleteCancelled)
                        return@onIntent
                    }
                    val operation = DeletionRequest(statusId, status.id, targetStatus.account.id, manager)
                    val submitted = manager.session.submit(operation, mainContext, ioContext) { error ->
                        if (error == null) {
                            deleted = true
                            if (isActive) publish(Label.StatusDeleted(statusId)) else manager.session.removed(statusId)
                        } else if (isActive && (error as? TackleException)?.action == TackleException.Action.LOGOUT) {
                            publish(Label.ErrorCaught(error))
                        }
                    }
                    if (!submitted) dispatch(Msg.DeleteCancelled)
                }

                onIntent<Intent.OnTranslateClicked> {
                    if (state().translationInProgress) return@onIntent
                    launch {
                        dispatch(Msg.MenuVisibilityChanged(false))

                        val post = targetStatus
                        val cached = state().translation
                        val revision = state().pollRevision
                        dispatch(Msg.TranslationRequested)
                        unwrap(
                            result = sessionCall { manager.translate(post, cached) },
                            onSuccess = { translation: Translation ->
                                if (revision == state().pollRevision) {
                                    dispatch(Msg.StatusTranslated(translation))
                                    forward(Action.RefreshContextMenu)
                                }
                            },
                            onError = { throwable: Throwable ->
                                if (revision == state().pollRevision) dispatch(Msg.TranslationFailed)
                                publish(Label.ErrorCaught(throwable))
                            },
                        )
                    }
                }

                onIntent<Intent.OnShowOriginalClicked> {
                    dispatch(Msg.MenuVisibilityChanged(false))
                    dispatch(Msg.ShowOriginalRequested)
                    forward(Action.RefreshContextMenu)
                }

                onIntent<Intent.OnFavouriteClicked> { forward(Action.ChangeSaved.FAVOURITE) }
                onIntent<Intent.OnBookmarkClicked> { forward(Action.ChangeSaved.BOOKMARK) }
                onAction<Action.ChangeSaved> { action ->
                    if (!manager.session.isCurrent() || !pending.add(action.intent)) return@onAction
                    val original = targetStatus
                    dispatch(Msg.MenuVisibilityChanged(false))
                    dispatch(action.optimisticChange(original))
                    launch {
                        val result = sessionCall {
                            when (action) {
                                Action.ChangeSaved.FAVOURITE -> manager.favourite(original.id, !original.favourited)
                                Action.ChangeSaved.BOOKMARK -> manager.bookmark(original.id, !original.bookmarked)
                            }
                        }
                        unwrap(
                            result = result,
                            onSuccess = {
                                dispatch(action.changeFrom(it))
                                confirmedChange = true
                            },
                            onError = {
                                dispatch(action.changeFrom(original))
                                publish(Label.ErrorCaught(it))
                            },
                        )
                        forward(Action.RefreshContextMenu)
                        settle(action.intent)
                    }
                }

                onIntent<Intent.OnReblogClicked> { intent ->
                    if (!manager.session.isCurrent() || !pending.add(intent)) return@onIntent
                    launch {
                        val statusId = targetStatus.id
                        val oldValue = targetStatus.reblogged
                        val newValue = !oldValue
                        val oldCounter = targetStatus.reblogsCount
                        val newCounter = oldCounter.afterToggle(newValue)

                        dispatch(Msg.StatusReblogged(newValue, newCounter))

                        unwrap(
                            result = sessionCall { manager.boost(statusId, newValue) },
                            onSuccess = {
                                val original = it.reblog ?: it
                                dispatch(Msg.StatusReblogged(original.reblogged, original.reblogsCount))
                                confirmedChange = true
                                forward(Action.RefreshContextMenu)
                            },
                            onError = { throwable: Throwable ->
                                publish(Label.ErrorCaught(throwable))
                                dispatch(Msg.StatusReblogged(oldValue, oldCounter))
                                forward(Action.RefreshContextMenu)
                            },
                        )
                        settle(intent)
                    }
                }

                onIntent<Intent.OnPinClicked> { intent ->
                    if (!manager.session.isCurrent() || !pending.add(intent)) return@onIntent
                    launch {
                        val statusId = targetStatus.id
                        val oldValue = targetStatus.pinned
                        val newValue = !oldValue

                        dispatch(Msg.StatusPinned(newValue))

                        unwrap(
                            result = sessionCall { manager.pin(statusId, newValue) },
                            onSuccess = {
                                dispatch(Msg.StatusPinned(it.pinned))
                                confirmedChange = true
                                forward(Action.RefreshContextMenu)
                            },
                            onError = { throwable: Throwable ->
                                publish(Label.ErrorCaught(throwable))
                                dispatch(Msg.StatusPinned(oldValue))
                                forward(Action.RefreshContextMenu)
                            },
                        )
                        settle(intent)
                    }
                }

                onIntent<Intent.OnMuteClicked> { intent ->
                    if (!manager.session.isCurrent() || !pending.add(intent)) return@onIntent
                    launch {
                        val statusId = targetStatus.id
                        val oldValue = targetStatus.muted
                        val newValue = !oldValue

                        dispatch(Msg.StatusMuted(newValue))

                        unwrap(
                            result = sessionCall { manager.mute(statusId, newValue) },
                            onSuccess = {
                                dispatch(Msg.StatusMuted(it.muted))
                                confirmedChange = true
                                forward(Action.RefreshContextMenu)
                            },
                            onError = { throwable: Throwable ->
                                publish(Label.ErrorCaught(throwable))
                                dispatch(Msg.StatusMuted(oldValue))
                                forward(Action.RefreshContextMenu)
                            },
                        )
                        settle(intent)
                    }
                }

                onIntent<Intent.OnShareClicked> {
                    launch {
                        val post = targetStatus
                        val url = post.url.takeIf { it.isNotBlank() } ?: return@launch
                        val title = post.account.displayName.ifBlank { post.account.username }

                        unwrap(
                            result = manager.share(title, url),
                            onSuccess = {},
                            onError = { publish(Label.ErrorCaught(it)) },
                        )
                    }
                }

                onIntent<Intent.OnMenuVisibilityChanged> {
                    dispatch(Msg.MenuVisibilityChanged(it.visible))
                    if (it.visible) forward(Action.RefreshContextMenu)
                }

                onIntent<Intent.OnPollOptionSelected> { selection ->
                    val poll = targetStatus.poll ?: return@onIntent
                    if (state().pollInProgress || !poll.canSelect || selection.index !in poll.options.indices) return@onIntent
                    if (selection.multiselect != poll.multiple) return@onIntent
                    val votes = poll.ownVotes.filter { it in poll.options.indices }.distinct()
                    val updated = when {
                        !poll.multiple -> listOf(selection.index)
                        selection.index in votes -> votes - selection.index
                        else -> (votes + selection.index).sorted()
                    }
                    dispatch(Msg.PollOptionsUpdated(updated))
                }

                onIntent<Intent.OnRefreshPollClicked> { forward(Action.UpdatePoll(vote = false)) }
                onIntent<Intent.OnVoteClicked> { forward(Action.UpdatePoll(vote = true)) }
                onAction<Action.UpdatePoll> { action ->
                    if (!manager.session.isCurrent()) return@onAction
                    val current = targetStatus.poll ?: return@onAction
                    if (state().pollInProgress || current.id.isBlank()) return@onAction
                    if (action.vote && !current.canSubmit) return@onAction
                    if (polls.resolve(current) != current || !polls.begin(current)) return@onAction
                    val intent = if (action.vote) Intent.OnVoteClicked else Intent.OnRefreshPollClicked
                    pending.add(intent)
                    dispatch(Msg.PollStarted(action.vote))
                    launch(start = CoroutineStart.UNDISPATCHED) {
                        var ambiguous = action.vote
                        var received: Poll? = null
                        val result = try {
                            sessionCall {
                                if (action.vote) manager.vote(current) else manager.refreshPoll(current)
                            }.also {
                                ensureActive()
                                received = it.getOrNull()
                                val code = (it.exceptionOrNull() as? TackleException.RemoteServerException)?.code
                                ambiguous = action.vote && it.isFailure && code !in REJECTED
                            }
                        } finally {
                            polls.finish(current, received, ambiguous)
                        }
                        unwrap(
                            result = result,
                            onSuccess = { receivedPoll ->
                                val resolved = polls.resolve(receivedPoll)
                                val changed = !current.hasSameChoices(resolved)
                                confirmedPoll = if (!resolved.voted && !changed) resolved.copy(ownVotes = emptyList()) else resolved
                                dispatch(Msg.PollUpdated(resolved, changed))
                                // Only a validated POST response, never a GET or a shared session update.
                                if (action.vote) publish(Label.VoteConfirmed(receivedPoll))
                                if (action.vote || resolved.voted || resolved.isClosed) confirmedChange = true
                                if (changed) forward(Action.RefreshContextMenu)
                            },
                            onError = {
                                dispatch(Msg.PollUpdated(polls.resolve(current), false))
                                dispatch(Msg.PollFailed)
                                publish(Label.ErrorCaught(it))
                            },
                        )
                        settle(intent)
                    }
                }

                onIntent<Intent.OnUrlClicked> {
                    launch {
                        unwrap(
                            result = manager.openUrl(it.url),
                            onSuccess = {},
                            onError = { publish(Label.ErrorCaught(it)) },
                        )
                    }
                }

                onIntent<Intent.ToggleFilter> {
                    dispatch(Msg.FilterToggled(it.action))
                }

                onIntent<Intent.SetMediaHidden> {
                    dispatch(Msg.MediaHiddenChanged(it.hidden))
                }

                onIntent<Intent.SetSpoilerExpanded> {
                    dispatch(Msg.SpoilerExpandedChanged(it.expanded))
                }
            },
            reducer = { msg ->
                when (msg) {
                    is Msg.DeleteRequested -> copy(menuVisible = false, deleteConfirmation = msg.confirmation, deleteFailed = false)
                    Msg.DeleteCancelled -> copy(deleteConfirmation = null)
                    is Msg.DeletionChanged -> copy(
                        deleteConfirmation = null,
                        deleting = msg.change.busy,
                        deleteFailed = !msg.change.busy && msg.change.row == status.id,
                    )
                    is Msg.MenuRefreshed -> copy(
                        menuActions = msg.actions,
                    )

                    is Msg.MenuVisibilityChanged -> copy(
                        menuVisible = msg.visible,
                    )

                    is Msg.TranslationRequested -> copy(
                        translation = null,
                        translationInProgress = true,
                        translationDisplayed = false,
                    )

                    is Msg.StatusTranslated -> copy(
                        translation = msg.translation,
                        translationInProgress = false,
                        translationDisplayed = true,
                    )

                    is Msg.TranslationFailed -> copy(
                        translationInProgress = false,
                    )

                    is Msg.ShowOriginalRequested -> copy(
                        translationDisplayed = false,
                    )

                    is Msg.StatusFavourited -> copy(
                        baseStatus = baseStatus.copy(
                            favourited = msg.favourited,
                            favouritesCount = msg.counter,
                            reblog = baseStatus.reblog?.copy(
                                favourited = msg.favourited,
                                favouritesCount = msg.counter,
                            )
                        ),
                    )

                    is Msg.StatusReblogged -> copy(
                        baseStatus = baseStatus.copy(
                            reblogged = msg.reblogged,
                            reblogsCount = msg.counter,
                            reblog = baseStatus.reblog?.copy(
                                reblogged = msg.reblogged,
                                reblogsCount = msg.counter,
                            )
                        ),
                    )

                    is Msg.StatusBookmarked -> copy(
                        baseStatus = baseStatus.copy(
                            bookmarked = msg.bookmarked,
                            reblog = baseStatus.reblog?.copy(
                                bookmarked = msg.bookmarked,
                            )
                        ),
                    )

                    is Msg.StatusPinned -> copy(
                        baseStatus = baseStatus.copy(
                            pinned = msg.pinned,
                            reblog = baseStatus.reblog?.copy(
                                pinned = msg.pinned,
                            )
                        ),
                    )

                    is Msg.StatusMuted -> copy(
                        baseStatus = baseStatus.copy(
                            muted = msg.muted,
                            reblog = baseStatus.reblog?.copy(
                                muted = msg.muted,
                            )
                        ),
                    )

                    is Msg.PollOptionsUpdated -> copy(
                        pollFailed = false,
                        baseStatus = baseStatus.copy(
                            poll = baseStatus.poll?.copy(
                                ownVotes = msg.options,
                            ),
                            reblog = baseStatus.reblog?.copy(
                                poll = baseStatus.reblog?.poll?.copy(
                                    ownVotes = msg.options,
                                ),
                            )
                        ),
                    )

                    is Msg.PollStarted -> copy(pollInProgress = true, pollSubmitting = msg.submitting, pollFailed = false)
                    Msg.PollFailed -> copy(pollInProgress = false, pollSubmitting = false, pollFailed = true)
                    is Msg.PollUpdated -> afterPollUpdate(msg)

                    is Msg.FilterToggled -> copy(
                        expandedFilters = if (msg.action in expandedFilters) expandedFilters - msg.action else expandedFilters + msg.action,
                    )

                    is Msg.MediaHiddenChanged -> copy(mediaHiddenOverride = msg.hidden)
                    is Msg.SpoilerExpandedChanged -> copy(spoilerExpandedOverride = msg.expanded)
                }
            }
        ) {}

    private fun State.afterPollUpdate(msg: Msg.PollUpdated): State {
        val updated = if (baseStatus.reblog != null) {
            baseStatus.copy(reblog = baseStatus.reblog?.copy(poll = msg.updatedPoll))
        } else {
            baseStatus.copy(poll = msg.updatedPoll)
        }
        val refreshed = copy(baseStatus = updated, pollInProgress = false, pollSubmitting = false)
        if (!msg.choicesChanged) return refreshed
        return refreshed.copy(
            pollRevision = pollRevision + 1,
            translation = null,
            translationDisplayed = false,
            translationInProgress = false,
        )
    }

    private sealed interface Action {
        data object ObserveDeletion : Action
        data object ObservePoll : Action
        data object RefreshContextMenu : Action
        data class UpdatePoll(val vote: Boolean) : Action

        enum class ChangeSaved(val intent: Intent) : Action {
            FAVOURITE(Intent.OnFavouriteClicked),
            BOOKMARK(Intent.OnBookmarkClicked);

            fun optimisticChange(post: Status): Msg = when (this) {
                FAVOURITE -> {
                    Msg.StatusFavourited(!post.favourited, post.favouritesCount.afterToggle(!post.favourited))
                }
                BOOKMARK -> Msg.StatusBookmarked(!post.bookmarked)
            }

            fun changeFrom(post: Status): Msg = when (this) {
                FAVOURITE -> Msg.StatusFavourited(post.favourited, post.favouritesCount)
                BOOKMARK -> Msg.StatusBookmarked(post.bookmarked)
            }
        }
    }

    private sealed interface Msg {
        data class DeleteRequested(val confirmation: DeleteConfirmation) : Msg
        data object DeleteCancelled : Msg
        data class DeletionChanged(val change: Deletion) : Msg
        data class MenuRefreshed(val actions: List<StatusContextAction>) : Msg
        data class MenuVisibilityChanged(val visible: Boolean) : Msg
        data object TranslationRequested : Msg
        data class StatusTranslated(val translation: Translation) : Msg
        data object TranslationFailed : Msg
        data object ShowOriginalRequested : Msg
        data class StatusFavourited(val favourited: Boolean, val counter: Int) : Msg
        data class StatusReblogged(val reblogged: Boolean, val counter: Int) : Msg
        data class StatusBookmarked(val bookmarked: Boolean) : Msg
        data class StatusPinned(val pinned: Boolean) : Msg
        data class StatusMuted(val muted: Boolean) : Msg
        data class PollOptionsUpdated(val options: List<Int>) : Msg
        data class PollStarted(val submitting: Boolean) : Msg
        data object PollFailed : Msg
        data class PollUpdated(val updatedPoll: Poll, val choicesChanged: Boolean) : Msg
        data class FilterToggled(val action: FilterAction) : Msg
        data class MediaHiddenChanged(val hidden: Boolean) : Msg
        data class SpoilerExpandedChanged(val expanded: Boolean) : Msg
    }

    private val CoroutineExecutorScope<State, Msg, Action, Label>.targetStatus: Status
        get() = with(state()) { baseStatus.reblog.takeIf { it != null } ?: baseStatus }
}

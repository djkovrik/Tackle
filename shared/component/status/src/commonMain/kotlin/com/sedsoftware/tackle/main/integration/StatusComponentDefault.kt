package com.sedsoftware.tackle.main.integration

import com.sedsoftware.tackle.main.domain.replyTarget
import kotlinx.coroutines.flow.MutableStateFlow
import com.sedsoftware.tackle.domain.model.UserPreferences
import com.arkivanov.decompose.Cancellation
import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.value.Value
import com.arkivanov.decompose.value.operator.map
import com.arkivanov.essenty.lifecycle.Lifecycle
import com.arkivanov.essenty.lifecycle.doOnStop
import com.arkivanov.essenty.lifecycle.doOnDestroy
import com.arkivanov.mvikotlin.core.instancekeeper.getStore
import com.arkivanov.mvikotlin.core.store.StoreFactory
import com.arkivanov.mvikotlin.extensions.coroutines.labels
import com.sedsoftware.tackle.domain.ComponentOutput
import com.sedsoftware.tackle.domain.MediaSource
import com.sedsoftware.tackle.domain.api.TackleDispatchers
import com.sedsoftware.tackle.domain.model.MediaAttachment
import com.sedsoftware.tackle.domain.model.Poll
import com.sedsoftware.tackle.domain.model.Status
import com.sedsoftware.tackle.domain.model.activeFilters
import com.sedsoftware.tackle.domain.model.type.FilterAction
import com.sedsoftware.tackle.domain.model.type.FilterContext
import com.sedsoftware.tackle.domain.model.type.MediaAttachmentType
import com.sedsoftware.tackle.main.StatusComponent
import com.sedsoftware.tackle.main.StatusComponent.Model
import com.sedsoftware.tackle.main.StatusComponentGateways
import com.sedsoftware.tackle.main.domain.StatusManager
import com.sedsoftware.tackle.main.domain.mentionedAccountId
import com.sedsoftware.tackle.main.model.StatusAction
import com.sedsoftware.tackle.main.model.StatusContextAction
import com.sedsoftware.tackle.main.store.StatusStore
import com.sedsoftware.tackle.main.store.StatusStore.Label
import com.sedsoftware.tackle.main.store.StatusStoreProvider
import com.sedsoftware.tackle.utils.extension.asValue
import com.sedsoftware.tackle.utils.extension.openableUrl
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class StatusComponentDefault(
    private val componentContext: ComponentContext,
    private val storeFactory: StoreFactory,
    private val api: StatusComponentGateways.Api,
    private val tools: StatusComponentGateways.Tools,
    private val dispatchers: TackleDispatchers,
    private val output: (ComponentOutput) -> Unit,
    private val status: Status,
    private val extendedInfo: Boolean,
    private val ownId: String,
    private val filterContext: FilterContext = FilterContext.HOME,
    settings: StatusComponentGateways.Settings? = null,
    private val isCurrentSource: () -> Boolean = { true },
    private val mediaSource: MediaSource? = null,
) : StatusComponent, ComponentContext by componentContext {

    private var preferences: UserPreferences? = UserPreferences()
    private var descriptions: MutableStateFlow<Boolean>? = null
    private val inactive get() = lifecycle.state < Lifecycle.State.STARTED
    private val instance = settings as? StatusComponentGateways.InstanceSettings
    private val domain = instance?.domain
    private val currentAccount = { (settings == null || settings.ownUserId == ownId) && instance?.domain == domain }
    private val currentSource: Boolean get() = currentAccount() && isCurrentSource()
    private val manager = StatusManager(api, tools, currentAccount)
    private val store: StatusStore =
        instanceKeeper.getStore {
            StatusStoreProvider(
                storeFactory = storeFactory,
                manager = manager,
                mainContext = dispatchers.main,
                ioContext = dispatchers.io,
                status = status,
                extendedInfo = extendedInfo,
                isOwn = ownId.isNotBlank() && (status.reblog ?: status).account.id == ownId,
            ).create()
        }

    init {
        val scope = CoroutineScope(dispatchers.main)

        scope.launch {
            store.labels.collect { label ->
                when (label) {
                    is Label.VoteConfirmed -> Unit // Consumed synchronously by the submitting row.
                    is Label.SavedStatusChanged -> output(ComponentOutput.SingleStatus.Updated(label.status))
                    is Label.StatusDeleted -> output(ComponentOutput.SingleStatus.Deleted(label.statusId))
                    is Label.ErrorCaught -> output(ComponentOutput.Common.ErrorCaught(label.exception))
                }
            }
        }

        lifecycle.doOnStop {
            descriptions?.value = false
            store.state.deleteConfirmation?.let { onDeleteDecision(it, confirmed = false) }
        }
        lifecycle.doOnDestroy {
            descriptions?.value = false
            scope.cancel()
        }
    }

    override val sourceRowId: String get() = status.id

    override val model: Value<Model> = store.asValue().map { state ->
        val row = stateToModel(state)
        val quote = row.status.quote
        row.copy(
            status = if (quote == null) row.status else row.status.copy(quote = quote.forContext(filterContext)),
            filters = state.baseStatus.activeFilters(filterContext),
            expandedFilters = state.expandedFilters,
        )
    }

    override fun onAuthorClick() {
        val id = model.value.status.account.id
        if (id.isNotBlank()) output(ComponentOutput.SingleStatus.AuthorRequested(id))
    }

    override fun onStatusClick(quoted: Boolean) {
        if (!model.value.postVisible) return
        val status = model.value.status
        val id = if (quoted) status.quote?.openableId ?: return else status.reblog?.id ?: status.id
        output(ComponentOutput.SingleStatus.ThreadRequested(id))
    }

    override fun onHistoryClick() {
        if (inactive) return
        val row = model.value.status
        val original = row.reblog ?: row
        if (original.editedAt != null) {
            output(ComponentOutput.SingleStatus.HistoryRequested(original.id))
        }
    }

    override fun onStatusAction(action: StatusAction) {
        if (!manager.session.isCurrent()) return
        when (action) {
            StatusAction.FAVOURITE -> store.accept(StatusStore.Intent.OnFavouriteClicked)
            StatusAction.REBLOG -> store.accept(StatusStore.Intent.OnReblogClicked)
            StatusAction.SHARE -> store.accept(StatusStore.Intent.OnShareClicked)
            StatusAction.REPLY -> output(ComponentOutput.SingleStatus.ReplyCalled(status.replyTarget(ownId)))
        }
    }

    override fun onMenuActionClick(action: StatusContextAction) {
        if (inactive) return
        onMenuRequest(false)
        // A retained menu callback cannot grant a command after a row or permission change.
        if (!manager.session.isCurrent() || !currentSource) return
        val row = model.value
        if (!row.postVisible || action !in row.menuActions) return
        when (action) {
            StatusContextAction.QUOTE, StatusContextAction.REQUEST_QUOTE -> requestQuote()
            StatusContextAction.QUOTES -> {
                output(ComponentOutput.SingleStatus.QuotesRequested(model.value.status.id))
            }
            StatusContextAction.FAVOURITED_BY, StatusContextAction.REBLOGGED_BY -> {
                output(ComponentOutput.SingleStatus.ReactionsRequested(model.value.status.id, action == StatusContextAction.REBLOGGED_BY))
            }
            StatusContextAction.TRANSLATE -> store.accept(StatusStore.Intent.OnTranslateClicked)
            StatusContextAction.SHOW_ORIGINAL -> store.accept(StatusStore.Intent.OnShowOriginalClicked)
            StatusContextAction.REPORT -> requestReport()
            StatusContextAction.EDIT -> {
                val original = model.value.status
                if (ownId.isNotBlank() && original.account.id == ownId) {
                    output(ComponentOutput.SingleStatus.EditRequested(original))
                }
            }
            StatusContextAction.DELETE -> if (canDelete()) {
                store.accept(StatusStore.Intent.OnDeleteClicked)
            }
            StatusContextAction.PIN -> store.accept(StatusStore.Intent.OnPinClicked)
            StatusContextAction.UNPIN -> store.accept(StatusStore.Intent.OnPinClicked)
            StatusContextAction.BOOKMARK -> store.accept(StatusStore.Intent.OnBookmarkClicked)
            StatusContextAction.UNBOOKMARK -> store.accept(StatusStore.Intent.OnBookmarkClicked)
            StatusContextAction.MUTE -> store.accept(StatusStore.Intent.OnMuteClicked)
            StatusContextAction.UNMUTE -> store.accept(StatusStore.Intent.OnMuteClicked)
        }
    }

    private fun requestQuote() {
        if (!currentSource) return
        manager.quoteTarget(model.value.status)?.let { output(ComponentOutput.SingleStatus.QuoteCalled(it)) }
    }

    private fun canDelete(): Boolean {
        val row = model.value
        val original = status.reblog ?: status
        return row.isOwn && row.postVisible && row.status.id == original.id && original.id.isNotBlank() &&
            original.account.id == ownId && currentSource
    }

    override fun onDeleteDecision(confirmation: StatusComponent.DeleteConfirmation, confirmed: Boolean) {
        if (lifecycle.state == Lifecycle.State.DESTROYED || store.state.deleteConfirmation !== confirmation) return
        store.accept(StatusStore.Intent.DeleteDecision(confirmation, confirmed && !inactive && canDelete()))
    }

    private fun requestReport() {
        val row = model.value
        val post = row.status
        if (row.postVisible && post.account.id != ownId) {
            output(ComponentOutput.SingleStatus.ReportRequested(post.account.id, post.account.acct, post.id))
        }
    }

    override fun onMenuRequest(visible: Boolean) {
        if (lifecycle.state == Lifecycle.State.DESTROYED) return
        if (visible && (inactive || !currentSource)) return
        store.accept(StatusStore.Intent.OnMenuVisibilityChanged(visible))
    }

    override fun onPollSelect(index: Int, multiselect: Boolean) {
        store.accept(StatusStore.Intent.OnPollOptionSelected(index, multiselect))
    }

    override fun onRefreshPollClick() {
        store.accept(StatusStore.Intent.OnRefreshPollClicked)
    }

    override fun onVoteClick() {
        if (!manager.session.isCurrent()) return
        store.accept(StatusStore.Intent.OnVoteClicked)
    }

    override fun observeVote(observer: (Poll) -> Unit): Cancellation {
        // Forward before SavedStatusChanged can replace this child in the parent list.
        val subscription = store.labels(com.arkivanov.mvikotlin.core.rx.observer { label ->
            if (label is Label.VoteConfirmed && !inactive && currentSource) observer(label.poll)
        })
        return Cancellation { subscription.dispose() }
    }

    override fun onUrlClick(url: String) {
        store.accept(StatusStore.Intent.OnUrlClicked(url))
    }

    override fun onHashTagClick(hashTag: String) {
        output(ComponentOutput.SingleStatus.HashTagClicked(hashTag))
    }

    override fun onMentionClick(mention: String) {
        val id = model.value.status.mentionedAccountId(mention)
        if (id != null) output(ComponentOutput.SingleStatus.AuthorRequested(id))
        else output(ComponentOutput.SingleStatus.MentionClicked(mention))
    }

    override fun onAlternateTextRequest(text: String) {
        if (inactive) return
        val attachment = model.value.status.mediaAttachments.singleOrNull() ?: return
        if (attachment.description == text) onAlternateTextRequest(listOf(attachment))
    }

    override fun onReadingPreferencesChanged(preferences: UserPreferences?) {
        this.preferences = preferences
        if (preferences == null || !model.value.expandPost(preferences)) descriptions?.value = false
    }

    override fun onAlternateTextRequest(source: List<MediaAttachment>, videoIndex: Int?) {
        if (inactive || !currentSource) return
        val current = model.value
        val reading = preferences ?: return
        val alternateText = current.resolveAlternateText(source, reading.expandSpoilers, videoIndex) ?: return
        descriptions?.value = false
        val active = MutableStateFlow(true)
        descriptions = active
        val mediaType = when {
            videoIndex != null -> source[videoIndex].type
            source.any { it.type == MediaAttachmentType.IMAGE } -> MediaAttachmentType.IMAGE
            else -> source.firstOrNull { it.type != MediaAttachmentType.UNKNOWN }?.type
        }
        output(ComponentOutput.SingleStatus.AlternateTextClicked(alternateText, current.status.id, active, mediaType))
    }

    override fun canAccessAttachment(attachment: MediaAttachment): Boolean {
        val reading = preferences ?: return false
        val current = model.value
        return !inactive && currentSource &&
            current.mediaVisible && current.expandPost(reading) && !current.hideMedia(reading) &&
            current.status.mediaAttachments.singleOrNull { it == attachment } != null
    }

    override fun onAttachmentClick(attachment: MediaAttachment) {
        if (canAccessAttachment(attachment)) openAttachment(attachment)
    }

    private fun openAttachment(attachment: MediaAttachment) {
        when (attachment.type) {
            MediaAttachmentType.IMAGE -> {
                val images = model.value.status.mediaAttachments.filter { it.type == MediaAttachmentType.IMAGE }
                val index = images.indexOfFirst { it.id == attachment.id }
                if (index < 0) return
                output(
                    ComponentOutput.SingleStatus.ViewImage(
                        statusId = model.value.status.id,
                        source = mediaSource,
                        attachments = images,
                        selectedIndex = index,
                    )
                )
            }

            MediaAttachmentType.GIF -> {
                output(
                    ComponentOutput.SingleStatus.ViewImage(
                        statusId = model.value.status.id,
                        source = mediaSource,
                        attachments = listOf(attachment),
                        selectedIndex = 0,
                    )
                )
            }

            MediaAttachmentType.GIFV,
            MediaAttachmentType.VIDEO -> {
                output(
                    ComponentOutput.SingleStatus.ViewVideo(
                        statusId = model.value.status.id,
                        source = mediaSource,
                        attachment = attachment,
                    )
                )
            }

            MediaAttachmentType.UNKNOWN -> attachment.openableUrl?.let(::onUrlClick)
            else -> Unit
        }
    }

    override fun onFilterToggle(action: FilterAction) {
        if (action == FilterAction.WARN || action == FilterAction.BLUR) store.accept(StatusStore.Intent.ToggleFilter(action))
        if (!model.value.mediaVisible) descriptions?.value = false
    }

    override fun onMediaHiddenChange(hidden: Boolean) {
        store.accept(StatusStore.Intent.SetMediaHidden(hidden))
    }

    override fun onSpoilerExpandedChange(expanded: Boolean) {
        store.accept(StatusStore.Intent.SetSpoilerExpanded(expanded))
        if (!expanded) descriptions?.value = false
    }
}

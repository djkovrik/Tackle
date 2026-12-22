package com.sedsoftware.tackle.domain

import kotlinx.coroutines.flow.StateFlow
import com.sedsoftware.tackle.domain.model.AlternateText
import com.sedsoftware.tackle.domain.model.type.MediaAttachmentType
import com.sedsoftware.tackle.domain.model.QuoteTarget
import com.sedsoftware.tackle.domain.model.CustomEmoji
import com.sedsoftware.tackle.domain.model.MediaAttachment
import com.sedsoftware.tackle.domain.model.ReplyTarget
import com.sedsoftware.tackle.domain.model.ScheduledStatus
import com.sedsoftware.tackle.domain.model.Status

// The owner of the rows outlives the lazy UI. Observe the exact revision until viewer disposal.
fun interface MediaSource {
    fun observeRemoval(removed: () -> Unit): () -> Unit
}

sealed class ComponentOutput {

    sealed class Auth : ComponentOutput() {
        data object AuthFlowCompleted : Auth()
    }

    sealed class ProfileTab : ComponentOutput() {
        data object FollowedTagsRequested : ProfileTab()
        data object CollectionsRequested : ProfileTab()
        data object OwnProfileRequested : ProfileTab()
        data object EndorsementsRequested : ProfileTab()
        data object PreferencesRequested : ProfileTab()
        data object FiltersRequested : ProfileTab()
        data object ModerationRequested : ProfileTab()
        data object FeaturedTagsRequested : ProfileTab()
        data class AddressRequested(val address: String) : ProfileTab()
        data object LogoutRequested : ProfileTab()
    }

    sealed class HomeTab : ComponentOutput() {
        data object FindPeopleRequested : HomeTab()
        data object EditorRequested : HomeTab()
        data object FavouritesRequested : HomeTab()
        data object InboxRequested : HomeTab()
        data object InstanceRequested : HomeTab()
        data object ListsRequested : HomeTab()
        data object BookmarksRequested : HomeTab()
        data object ScheduledStatusesRequested : HomeTab()
    }

    sealed class StatusEditor : ComponentOutput() {
        data class EmojiSelected(val emoji: CustomEmoji) : StatusEditor()
        data class PendingAttachmentsCountUpdated(val count: Int) : StatusEditor()
        data class LoadedAttachmentsCountUpdated(val count: Int) : StatusEditor()
        data class StatusPublished(val status: Status) : StatusEditor()
        data class StatusUpdated(val status: Status) : StatusEditor()
        data class ScheduledStatusPublished(val status: ScheduledStatus) : StatusEditor()
        data object BackButtonClicked : StatusEditor()
        data class AttachmentDetailsRequested(val attachment: MediaAttachment) : StatusEditor()
        data object AttachmentDataUpdated : StatusEditor()
    }

    sealed class SingleStatus : ComponentOutput() {
        data class Deleted(val statusId: String) : SingleStatus()
        data class Updated(val status: Status) : SingleStatus()
        data class ReportRequested(val accountId: String, val handle: String, val statusId: String) : SingleStatus()
        data class CollectionRequested(val id: String) : SingleStatus()
        data class AuthorRequested(val accountId: String) : SingleStatus()
        data class ThreadRequested(val statusId: String) : SingleStatus()
        data class HistoryRequested(val statusId: String) : SingleStatus()
        data class ReactionsRequested(val statusId: String, val reblogs: Boolean) : SingleStatus()
        data class EditRequested(val status: Status) : SingleStatus()
        data class QuoteCalled(val target: QuoteTarget) : SingleStatus()
        data class QuotesRequested(val statusId: String) : SingleStatus()
        data class ReplyCalled(val target: ReplyTarget) : SingleStatus()
        data class HashTagClicked(val hashTag: String) : SingleStatus()
        data class MentionClicked(val mention: String) : SingleStatus()
        data class AlternateTextClicked(
            val alternateText: AlternateText,
            val statusId: String? = null,
            val active: StateFlow<Boolean>? = null,
            val mediaType: MediaAttachmentType? = null,
        ) : SingleStatus() {
            constructor(text: String) : this(AlternateText(text))
        }
        data class ViewImage(
            val attachments: List<MediaAttachment>,
            val selectedIndex: Int,
            val statusId: String,
            val source: MediaSource? = null,
        ) : SingleStatus()
        data class ViewVideo(val attachment: MediaAttachment, val statusId: String, val source: MediaSource? = null) : SingleStatus()
    }

    sealed class Common : ComponentOutput() {
        data class ErrorCaught(val throwable: Throwable) : Common()
    }
}

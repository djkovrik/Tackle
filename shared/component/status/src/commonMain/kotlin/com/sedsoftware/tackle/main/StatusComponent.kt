package com.sedsoftware.tackle.main

import com.arkivanov.decompose.Cancellation
import com.arkivanov.decompose.value.Value
import com.sedsoftware.tackle.domain.model.AlternateText
import com.sedsoftware.tackle.domain.model.FilterResult
import com.sedsoftware.tackle.domain.model.MediaAttachment
import com.sedsoftware.tackle.domain.model.Poll
import com.sedsoftware.tackle.domain.model.Status
import com.sedsoftware.tackle.domain.model.Translation
import com.sedsoftware.tackle.domain.model.UserPreferences
import com.sedsoftware.tackle.domain.model.type.FilterAction
import com.sedsoftware.tackle.domain.model.type.MediaAttachmentType
import com.sedsoftware.tackle.main.model.StatusAction
import com.sedsoftware.tackle.main.model.StatusContextAction
import com.sedsoftware.tackle.main.model.menuGroups

interface StatusLinks {
    fun onAuthorClick()
    fun onUrlClick(url: String)
    fun onHashTagClick(hashTag: String)
    fun onMentionClick(mention: String)
}

interface StatusMediaActions {
    fun onReadingPreferencesChanged(preferences: UserPreferences?)
    fun onAlternateTextRequest(text: String)
    fun onAlternateTextRequest(source: List<MediaAttachment>, videoIndex: Int? = null)
    fun canAccessAttachment(attachment: MediaAttachment): Boolean
    fun onAttachmentClick(attachment: MediaAttachment)
    fun onMediaHiddenChange(hidden: Boolean)
    fun onSpoilerExpandedChange(expanded: Boolean)
    fun onFilterToggle(action: FilterAction)
}

interface StatusComponent : StatusLinks, StatusMediaActions {
    /** Identity of the list entry, including the wrapper when this post is a boost. */
    val sourceRowId: String get() = model.value.status.id

    val model: Value<Model>

    fun onStatusClick(quoted: Boolean = false)
    fun onHistoryClick()
    fun onStatusAction(action: StatusAction)
    fun onMenuActionClick(action: StatusContextAction)
    fun onDeleteDecision(confirmation: DeleteConfirmation, confirmed: Boolean) = Unit
    fun onMenuRequest(visible: Boolean)
    fun onPollSelect(index: Int, multiselect: Boolean)
    fun onVoteClick()
    /** Only this row's confirmed submissions. No replay to a subsequent visitor. */
    fun observeVote(observer: (Poll) -> Unit): Cancellation = Cancellation {}
    fun onRefreshPollClick()

    // Each dialog owns a distinct, single-use decision, including retries for the same post.
    class DeleteConfirmation internal constructor(internal val originalId: String)

    data class Model(
        val status: Status,
        val rebloggedBy: String,
        val reblogAvailable: Boolean,
        val extendedInfo: Boolean,
        val isOwn: Boolean,
        val menuVisible: Boolean,
        val menuActions: List<StatusContextAction>,
        val translation: Translation?,
        val translationInProgress: Boolean,
        val translationDisplayed: Boolean,
        val mediaHiddenOverride: Boolean? = null,
        val spoilerExpandedOverride: Boolean? = null,
        val pollInProgress: Boolean = false,
        val pollSubmitting: Boolean = false,
        val pollFailed: Boolean = false,
        val filters: List<FilterResult> = status.filtered,
        val expandedFilters: Set<FilterAction> = emptySet(),
        val deleteConfirmation: DeleteConfirmation? = null,
        val deleting: Boolean = false,
        val deleteFailed: Boolean = false,
    ) {
        val menuGroups: List<List<StatusContextAction>> get() {
            val available = if (deleting) menuActions - StatusContextAction.DELETE else menuActions
            return available.menuGroups(isOwn)
        }

        fun hideMedia(preferences: UserPreferences): Boolean = mediaHiddenOverride ?: when (preferences.expandMedia) {
            "show_all" -> false
            "hide_all" -> true
            else -> status.sensitive
        }

        fun expandPost(preferences: UserPreferences): Boolean = expandPost(preferences.expandSpoilers)

        private fun expandPost(expandSpoilers: Boolean): Boolean =
            status.spoilerText.isEmpty() || (spoilerExpandedOverride ?: expandSpoilers)

        // Recheck both gates on invocation. The captured list identifies the source only.
        fun resolveAlternateText(
            source: List<MediaAttachment>,
            expandSpoilers: Boolean,
            videoIndex: Int? = null,
        ): AlternateText? {
            val attachments = status.mediaAttachments
            if (!mediaVisible || !expandPost(expandSpoilers) || source != attachments) return null
            if (videoIndex != null) {
                return attachments.getOrNull(videoIndex)
                    ?.takeIf { it.type in listOf(MediaAttachmentType.VIDEO, MediaAttachmentType.GIFV, MediaAttachmentType.GIF) }
                    ?.description?.takeIf { it.isNotBlank() }?.let { AlternateText(it) }
            }
            return photoDescriptions(attachments)
        }

        private fun photoDescriptions(attachments: List<MediaAttachment>): AlternateText? {
            val photos = attachments.filter { it.type == MediaAttachmentType.IMAGE }
            if (photos.size > 1) {
                val descriptions = attachments.mapIndexedNotNull { index, item ->
                    if (item.type != MediaAttachmentType.IMAGE || item.description.isBlank()) null
                    else AlternateText.Description(index + 1, item.description)
                }
                return descriptions.takeIf { it.isNotEmpty() }?.let { AlternateText(AlternateText.Source.MOSAIC, it) }
            }
            return (photos.singleOrNull() ?: attachments.firstOrNull { it.type != MediaAttachmentType.UNKNOWN })
                ?.description?.takeIf { it.isNotBlank() }?.let { AlternateText(it) }
        }

        val hidden = filters.any { it.filter.filterAction == FilterAction.HIDE }
        val postWarnings = filters.map { it.filter }
            .filter { it.filterAction == FilterAction.WARN || it.filterAction == FilterAction.UNKNOWN }
            .map { it.title }.distinct()
        val mediaWarnings = filters.map { it.filter }.filter { it.filterAction == FilterAction.BLUR }.map { it.title }.distinct()
        val postVisible = !hidden && (postWarnings.isEmpty() || FilterAction.WARN in expandedFilters)
        val mediaVisible = postVisible && (mediaWarnings.isEmpty() || FilterAction.BLUR in expandedFilters)
    }
}

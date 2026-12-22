package com.sedsoftware.tackle.main

import com.arkivanov.decompose.value.Value
import com.sedsoftware.tackle.domain.model.FilterResult
import com.sedsoftware.tackle.domain.model.MediaAttachment
import com.sedsoftware.tackle.domain.model.Status
import com.sedsoftware.tackle.domain.model.Translation
import com.sedsoftware.tackle.domain.model.UserPreferences
import com.sedsoftware.tackle.domain.model.type.FilterAction
import com.sedsoftware.tackle.main.model.StatusAction
import com.sedsoftware.tackle.main.model.StatusContextAction

interface StatusLinks {
    fun onAuthorClick()
    fun onUrlClick(url: String)
    fun onHashTagClick(hashTag: String)
    fun onMentionClick(mention: String)
}

interface StatusComponent : StatusLinks {

    val model: Value<Model>

    fun onStatusClick(quoted: Boolean = false)
    fun onHistoryClick()
    fun onStatusAction(action: StatusAction)
    fun onMenuActionClick(action: StatusContextAction)
    fun onMenuRequest(visible: Boolean)
    fun onPollSelect(index: Int, multiselect: Boolean)
    fun onVoteClick()
    fun onRefreshPollClick()
    fun onAlternateTextRequest(text: String)
    fun onAttachmentClick(attachment: MediaAttachment)
    fun onMediaHiddenChange(hidden: Boolean)
    fun onSpoilerExpandedChange(expanded: Boolean)
    fun onFilterToggle(action: FilterAction)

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
    ) {
        fun hideMedia(preferences: UserPreferences): Boolean = mediaHiddenOverride ?: when (preferences.expandMedia) {
            "show_all" -> false
            "hide_all" -> true
            else -> status.sensitive
        }

        fun expandPost(preferences: UserPreferences): Boolean =
            status.spoilerText.isEmpty() || (spoilerExpandedOverride ?: preferences.expandSpoilers)

        val hidden = filters.any { it.filter.filterAction == FilterAction.HIDE }
        val postWarnings = filters.map { it.filter }
            .filter { it.filterAction == FilterAction.WARN || it.filterAction == FilterAction.UNKNOWN }
            .map { it.title }.distinct()
        val mediaWarnings = filters.map { it.filter }.filter { it.filterAction == FilterAction.BLUR }.map { it.title }.distinct()
        val postVisible = !hidden && (postWarnings.isEmpty() || FilterAction.WARN in expandedFilters)
        val mediaVisible = postVisible && (mediaWarnings.isEmpty() || FilterAction.BLUR in expandedFilters)
    }
}

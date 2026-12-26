package com.sedsoftware.tackle.root

import com.arkivanov.decompose.value.Value
import com.sedsoftware.tackle.domain.model.Account
import com.sedsoftware.tackle.domain.model.AppLocale
import com.sedsoftware.tackle.domain.model.FollowOptions
import com.sedsoftware.tackle.domain.model.Relationship
import com.sedsoftware.tackle.domain.model.type.ProfileSection
import com.sedsoftware.tackle.statuslist.StatusListComponent
import com.sedsoftware.tackle.utils.DraftInput

interface AccountProfileComponent : ProfileRelationshipActions {
    val retainedFeeds: Collection<StatusListComponent>

    fun onCoverFailed(url: String)
    fun onBack()
    fun onRetry(source: Model = model.value)
    fun onMovedClick(scrollPx: Int = 0, visit: Int = model.value.visit)
    fun onMovedRestored()
    fun onCollectionsClick()
    fun onFeaturedTagClick(tag: String, source: Model = model.value, offset: Int = 0)
    fun onProfileList(list: ProfileList?, source: Model)
    fun onProfileFocusRestored(source: Model)
    fun onListsClick()
    fun onSafetyClick()
    fun onSectionClick(section: ProfileSection, source: Model = model.value)
    fun isCurrentSection(source: Model): Boolean

    data class Model(
        val account: Account? = null,
        val section: ProfileSection = ProfileSection.POSTS,
        val postsMode: ProfileSection = ProfileSection.POSTS,
        val selection: Int = 0,
        val feed: StatusListComponent? = null,
        val bio: String = "",
        val loading: Boolean = true,
        val failed: Boolean = false,
        val address: String = "",
        val relationship: Relationship? = null,
        val relationshipBusy: Boolean = false,
        val relationshipWriting: Boolean = false,
        val relationshipFailed: Boolean = false,
        val followSettings: FollowSettings? = null,
        val followFailed: Boolean = false,
        val changeFailed: Boolean = false,
        val detail: ProfileDetail? = null,
        val notice: DetailNotice? = null,
        val successCount: Int = 0,
        val featuredTags: List<String> = emptyList(),
        val familiarFollowers: List<Account> = emptyList(),
        val profileList: ProfileList? = null,
        val listRevision: Int = 0,
        val returnFocus: ProfileFocus? = null,
        val familiarBusy: Boolean = false,
        val familiarFailed: Boolean = false,
        // A callback from the previous visit must not navigate again after Back.
        val visit: Int = 0,
        val coverFailed: Boolean = false,
        val fullAttempt: Int = 0,
        val relationshipAttempt: Int = 0,
        val familiarAttempt: Int = 0,
        val movedReturnPx: Int? = null,
        val canOpenCollections: Boolean = false,
        val canModerate: Boolean = false,
    ) {
        val destination: Account?
            get() {
                val origin = account ?: return null
                return origin.moved?.takeIf { target ->
                    target.id.isNotBlank() && target.id == target.id.trim() && target.id != origin.id
                }
            }

        val canOpenLists: Boolean
            get() = canModerate && relationshipAvailable && followSettings == null && detail == null

        internal val dirtyNote: Boolean
            get() = detail != null && detail.page != DetailPage.REMOVE && detail.draft != relationship?.note

        val canOpenDetail: Boolean
            get() = canOpenLists && relationship?.id == account?.id

        val canRemoveFollower: Boolean get() = canOpenDetail && relationship?.followedBy == true

        val relationshipAvailable: Boolean get() = !relationshipBusy && !relationshipFailed && relationship?.blocking == false
    }

    companion object {
        private val languageCode = Regex("[a-zA-Z]{2}")

        internal fun validCode(code: String) = languageCode.matches(code)

        /** An empty list removes the filter. Invalid input must never clear an existing filter. */
        fun parseLanguages(text: String): List<String>? {
            if (text.isBlank()) return emptyList()
            val codes = text.split(',').map { it.trim() }
            if (!codes.all(languageCode::matches)) return null
            return codes.map { it.lowercase() }.distinct()
        }
    }
}

enum class ProfileList { FAMILIAR, TAGS }

// A null key returns to the control that opened the list.
data class ProfileFocus(val list: ProfileList, val key: String?, val offset: Int = 0)

interface ProfileRelationshipActions {
    val model: Value<AccountProfileComponent.Model>

    fun onRetryFamiliar(source: AccountProfileComponent.Model = model.value)
    fun onReaderBlocksChanged(accountId: String)
    fun onRetryRelationship(source: AccountProfileComponent.Model = model.value)
    fun onFollow(source: AccountProfileComponent.Model = model.value)
    fun onUnfollow(source: AccountProfileComponent.Model = model.value)
    fun onRetryChange(source: AccountProfileComponent.Model = model.value)
    fun onOpenOptions(source: AccountProfileComponent.Model)
    fun onEditOptions(options: FollowOptions, source: AccountProfileComponent.Model)
    fun onSaveOptions(source: AccountProfileComponent.Model)
    fun onCloseOptions(source: AccountProfileComponent.Model)
    fun onDetail(action: DetailAction, source: AccountProfileComponent.Model)
    fun onEditNote(text: String, source: AccountProfileComponent.Model)
    fun onFamiliarClick(id: String, source: AccountProfileComponent.Model = model.value, offset: Int = 0)
}

data class FollowSettings(
    val original: FollowOptions,
    val draft: FollowOptions = original,
    val failed: Boolean = false,
    val checking: Boolean = false,
    val locales: List<AppLocale> = emptyList(),
) {
    internal val languageChanges = DraftInput()

    fun onLanguageSelection(codes: List<String>) {
        languageChanges.update(!draft.equivalentTo(draft.copy(languages = codes)))
    }

    val dirty: Boolean get() = !original.equivalentTo(draft)
    val valid: Boolean get() = draft.languages.all { AccountProfileComponent.validCode(it) }
}

internal fun FollowOptions.equivalentTo(other: FollowOptions): Boolean =
    reblogs == other.reblogs && notify == other.notify &&
        languages.map { it.lowercase() }.toSet() == other.languages.map { it.lowercase() }.toSet()

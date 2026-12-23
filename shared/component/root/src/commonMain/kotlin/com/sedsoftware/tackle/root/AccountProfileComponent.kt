package com.sedsoftware.tackle.root

import com.arkivanov.decompose.value.Value
import com.sedsoftware.tackle.domain.model.Account
import com.sedsoftware.tackle.domain.model.FollowOptions
import com.sedsoftware.tackle.domain.model.Relationship
import com.sedsoftware.tackle.domain.model.type.ProfileSection
import com.sedsoftware.tackle.statuslist.StatusListComponent

interface AccountProfileComponent : ProfileRelationshipActions {
    val model: Value<Model>
    val retainedFeeds: Collection<StatusListComponent>

    fun onCoverFailed(url: String)
    fun onBack()
    fun onRetry(source: Model = model.value)
    fun onRetryRelationship(source: Model = model.value)
    fun onRetryFamiliar(source: Model = model.value)
    fun onMovedClick(scrollPx: Int = 0, visit: Int = model.value.visit)
    fun onMovedRestored()
    fun onCollectionsClick()
    fun onFeaturedTagClick(tag: String)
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
        val relationshipFailed: Boolean = false,
        val changeFailed: Boolean = false,
        // Edits are retried via the current draft, never via a generic button with a potentially stale value.
        val editFailed: Boolean = false,
        val successCount: Int = 0,
        val featuredTags: List<String> = emptyList(),
        val familiarFollowers: List<Account> = emptyList(),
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

        val canOpenLists: Boolean get() = canModerate && !relationshipBusy && !relationshipFailed && relationship != null
    }

    companion object {
        private val languageCode = Regex("[a-zA-Z]{2}")

        /** An empty list removes the filter. Invalid input must never clear an existing filter. */
        fun parseLanguages(text: String): List<String>? {
            if (text.isBlank()) return emptyList()
            val codes = text.split(',').map { it.trim() }
            if (!codes.all(languageCode::matches)) return null
            return codes.map { it.lowercase() }.distinct()
        }
    }
}

interface ProfileRelationshipActions {
    fun onFollow()
    fun onUnfollow()
    fun onFollowOptions(options: FollowOptions)
    fun onRemoveFollower()
    fun onSaveNote(note: String)
    fun onFamiliarClick(id: String)
    fun onRetryChange()
}

package com.sedsoftware.tackle.profile.integration

import com.arkivanov.decompose.value.MutableValue
import com.arkivanov.essenty.backhandler.BackDispatcher
import com.sedsoftware.tackle.profile.ProfileEditorComponent
import com.sedsoftware.tackle.profile.ProfileTabComponent
import com.sedsoftware.tackle.profile.ProfileTabComponent.Approval

class ProfileTabComponentPreview(
    override val accountLabel: String = "@alex@mastodon.social",
    collectionsAvailable: Boolean = false,
    approvalState: Approval = Approval(locked = false),
    editorState: ProfileEditorComponent.Model = ProfileEditorComponent.Model(),
) : ProfileTabComponent {
    override val backHandler = BackDispatcher()
    override val sessionValid = MutableValue(true)
    override fun canInteract() = true
    override val supportsCollections = MutableValue(collectionsAvailable)
    override fun onCollectionsClick() = Unit
    override fun onFollowedTagsClick() = Unit
    override val editor = ProfileEditorComponentPreview(editorState)
    override val approval = MutableValue(approvalState)
    override fun onApprovalChange(locked: Boolean) = Unit
    override fun onApprovalRetry() = Unit
    override fun onProfileClick() = Unit
    override fun onEndorsementsClick() = Unit
    override fun onFeaturedTagsClick() = Unit
    override fun onPreferencesClick() = Unit
    override fun onFiltersClick() = Unit
    override fun onModerationClick() = Unit
    override fun onAddressSubmit(address: String): Boolean = true
    override fun onLogoutClick() = Unit
}

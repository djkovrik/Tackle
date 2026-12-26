package com.sedsoftware.tackle.profile

import com.arkivanov.decompose.value.Value
import com.arkivanov.essenty.backhandler.BackHandlerOwner

interface ProfileTabComponent : BackHandlerOwner {
    val sessionValid: Value<Boolean>
    fun canInteract(): Boolean
    val editor: ProfileEditorComponent

    data class Approval(
        val locked: Boolean? = null,
        val busy: Boolean = false,
        val failed: Boolean = false,
    )

    val approval: Value<Approval>
    fun onApprovalChange(locked: Boolean)
    fun onApprovalRetry()

    val supportsCollections: Value<Boolean>
    fun onCollectionsClick()
    fun onFollowedTagsClick()

    val accountLabel: String
    fun onProfileClick()
    fun onEndorsementsClick()
    fun onFeaturedTagsClick()
    fun onPreferencesClick()
    fun onFiltersClick()
    fun onModerationClick()
    fun onAddressSubmit(address: String): Boolean
    fun onLogoutClick()
}

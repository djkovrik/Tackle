package com.sedsoftware.tackle.profile.integration

import com.sedsoftware.tackle.profile.ProfileTabComponent

class ProfileTabComponentPreview(
    override val accountLabel: String = "@alex@mastodon.social",
) : ProfileTabComponent {
    override fun onProfileClick() = Unit
    override fun onAddressSubmit(address: String): Boolean = true
    override fun onLogoutClick() = Unit
}

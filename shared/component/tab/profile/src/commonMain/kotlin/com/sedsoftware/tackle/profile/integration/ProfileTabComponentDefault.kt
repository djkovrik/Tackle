package com.sedsoftware.tackle.profile.integration

import com.arkivanov.decompose.ComponentContext
import com.sedsoftware.tackle.domain.ComponentOutput
import com.sedsoftware.tackle.profile.ProfileTabComponent

private val accountAddress = Regex("""[\w]+(?:@[\p{L}\d](?:[\p{L}\d-]*[\p{L}\d])?(?:\.[\p{L}\d](?:[\p{L}\d-]*[\p{L}\d])?)+)?""")

class ProfileTabComponentDefault(
    componentContext: ComponentContext,
    override val accountLabel: String,
    private val output: (ComponentOutput) -> Unit,
) : ProfileTabComponent, ComponentContext by componentContext {

    override fun onProfileClick() = output(ComponentOutput.ProfileTab.OwnProfileRequested)

    override fun onAddressSubmit(address: String): Boolean {
        val acct = address.trim().removePrefix("@")
        if (!accountAddress.matches(acct)) return false
        output(ComponentOutput.ProfileTab.AddressRequested(acct))
        return true
    }

    override fun onLogoutClick() {
        output(ComponentOutput.ProfileTab.LogoutRequested)
    }
}

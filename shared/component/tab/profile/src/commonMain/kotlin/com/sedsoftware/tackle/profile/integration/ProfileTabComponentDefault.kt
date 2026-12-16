package com.sedsoftware.tackle.profile.integration

import com.arkivanov.decompose.ComponentContext
import com.sedsoftware.tackle.domain.ComponentOutput
import com.sedsoftware.tackle.profile.ProfileTabComponent

class ProfileTabComponentDefault(
    componentContext: ComponentContext,
    override val accountLabel: String,
    private val output: (ComponentOutput) -> Unit,
) : ProfileTabComponent, ComponentContext by componentContext {

    override fun onLogoutClick() {
        output(ComponentOutput.ProfileTab.LogoutRequested)
    }
}

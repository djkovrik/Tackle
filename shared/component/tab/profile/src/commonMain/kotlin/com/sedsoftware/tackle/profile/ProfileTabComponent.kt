package com.sedsoftware.tackle.profile

interface ProfileTabComponent {
    val accountLabel: String
    fun onProfileClick()
    fun onAddressSubmit(address: String): Boolean
    fun onLogoutClick()
}

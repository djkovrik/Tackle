package com.sedsoftware.tackle.auth

import com.arkivanov.decompose.value.Value
import com.arkivanov.essenty.backhandler.BackHandlerOwner
import com.sedsoftware.tackle.auth.model.CredentialsState

interface AuthComponent : BackHandlerOwner {

    enum class BrowserNotice { LOGIN_FAILED, REGISTRATION_FAILED, REOPENED }

    class Visit(val active: Boolean)
    val visit: Value<Visit>
    val model: Value<Model>

    fun onTextInput(text: String)
    fun onRetryButtonClick()
    fun onAuthenticateClick()
    fun onRegisterClick()
    fun onCancelAuthClick()
    fun onShowLearnMore()
    fun onHideLearnMore()
    fun onJoinMastodonClick()

    data class Model(
        val textInput: String,
        val serverName: String,
        val serverDescription: String,
        val serverUsers: Long,
        val isLoadingServerInfo: Boolean,
        val isServerInfoLoaded: Boolean,
        val isServerInfoError: Boolean,
        val isOauthFlowActive: Boolean,
        val isLearnMoreVisible: Boolean,
        val credentialsState: CredentialsState,
        val registrationsOpen: Boolean? = null,
        val hasInvitation: Boolean = false,
        val approvalRequired: Boolean = false,
        val registrationStarted: Boolean = false,
        val registrationActive: Boolean = false,
        val browserNotice: AuthComponent.BrowserNotice? = null,
        val browserAttempt: Long = 0,
        val focusAfterRetry: Boolean = false,
    )
}

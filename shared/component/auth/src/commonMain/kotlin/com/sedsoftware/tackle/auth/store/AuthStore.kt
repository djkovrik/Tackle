package com.sedsoftware.tackle.auth.store

import com.arkivanov.mvikotlin.core.store.Store
import com.sedsoftware.tackle.auth.AuthComponent
import com.sedsoftware.tackle.auth.model.CredentialsState
import com.sedsoftware.tackle.auth.model.InstanceInfoState
import com.sedsoftware.tackle.auth.store.AuthStore.Intent
import com.sedsoftware.tackle.auth.store.AuthStore.Label
import com.sedsoftware.tackle.auth.store.AuthStore.State
import com.sedsoftware.tackle.domain.model.Instance

internal interface AuthStore : Store<Intent, State, Label> {

    fun consumeAuthorization(): Boolean

    sealed interface Intent {
        data class OnTextInput(val text: String) : Intent
        data object AuthorizationExpired : Intent
        data object OnRetryButtonClicked : Intent
        data object OnAuthenticateButtonClicked : Intent
        data object OnRegisterClicked : Intent
        data object OnCancelAuthClicked : Intent
        data class ShowLearnMore(val show: Boolean) : Intent
    }

    data class State(
        val userInput: String = "",
        val instanceInfo: Instance = Instance.empty(),
        val learnMoreVisible: Boolean = false,
        val instanceUrl: String = "",
        val inviteCode: String? = null,
        val registrationStarted: Boolean = false,
        val registrationActive: Boolean = false,
        val browserNotice: AuthComponent.BrowserNotice? = null,
        val browserAttempt: Long = 0,
        val focusAfterRetry: Boolean = false,
        val oauthFlowActive: Boolean = false,
        val instanceInfoState: InstanceInfoState = InstanceInfoState.IDLE,
        val credentialsState: CredentialsState = CredentialsState.NOT_CHECKED,
    )

    sealed class Label {
        data object NavigateToMainScreen : Label()
        data class ErrorCaught(val exception: Throwable) : Label()
    }
}

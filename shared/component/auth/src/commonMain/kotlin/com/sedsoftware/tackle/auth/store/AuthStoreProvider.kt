package com.sedsoftware.tackle.auth.store

import com.arkivanov.mvikotlin.core.store.Store
import com.arkivanov.mvikotlin.core.store.StoreFactory
import com.arkivanov.mvikotlin.extensions.coroutines.coroutineBootstrapper
import com.arkivanov.mvikotlin.extensions.coroutines.coroutineExecutorFactory
import com.sedsoftware.tackle.auth.AuthComponent.BrowserNotice
import com.sedsoftware.tackle.auth.domain.AuthFlowManager
import com.sedsoftware.tackle.auth.domain.ServerAddress
import com.sedsoftware.tackle.auth.model.CredentialsState
import com.sedsoftware.tackle.auth.model.InstanceInfoState
import com.sedsoftware.tackle.auth.store.AuthStore.Intent
import com.sedsoftware.tackle.auth.store.AuthStore.Label
import com.sedsoftware.tackle.auth.store.AuthStore.State
import com.sedsoftware.tackle.domain.StoreCreate
import com.sedsoftware.tackle.domain.TackleException.MissedRegistrationData
import com.sedsoftware.tackle.domain.TackleException.RemoteServerException
import com.sedsoftware.tackle.domain.model.Instance
import com.sedsoftware.tackle.domain.model.OAuthRegistration
import com.sedsoftware.tackle.utils.extension.isUnauthorized
import com.sedsoftware.tackle.utils.extension.unwrap
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.coroutines.CoroutineContext

internal class AuthStoreProvider(
    private val storeFactory: StoreFactory,
    private val manager: AuthFlowManager,
    private val mainContext: CoroutineContext,
    private val ioContext: CoroutineContext,
) {

    private var verifiedSession: () -> Boolean = { false }

    @StoreCreate
    fun create(autoInit: Boolean = true): AuthStore =
        object : AuthStore, Store<Intent, State, Label> by storeFactory.create<Intent, Action, Msg, State, Label>(
            name = "AuthStore",
            initialState = State(),
            autoInit = autoInit,
            bootstrapper = coroutineBootstrapper(mainContext) {
                dispatch(Action.CheckCurrentCredentials(refreshInstance = true))
            },
            executorFactory = coroutineExecutorFactory(mainContext) {
                var job: Job? = null
                var authJob: Job? = null
                var browserJob: Job? = null

                onAction<Action.CheckCurrentCredentials> { action ->
                    launch {
                        val verification = withContext(ioContext) { manager.verifySession(action.refreshInstance) }
                        if (!verification.current()) {
                            dispatch(Msg.CredentialsStateChanged(newState = CredentialsState.EXISTING_USER_CHECK_FAILED))
                            return@launch
                        }
                        unwrap(
                            result = verification.result,
                            onSuccess = { isCredentialsValid: Boolean ->
                                if (isCredentialsValid) {
                                    verifiedSession = verification.current
                                    dispatch(Msg.CredentialsStateChanged(newState = CredentialsState.AUTHORIZED))
                                    publish(Label.NavigateToMainScreen)
                                } else {
                                    dispatch(Msg.CredentialsStateChanged(newState = CredentialsState.UNAUTHORIZED))
                                }
                            },
                            onError = { throwable: Throwable ->
                                val forbidden = throwable is RemoteServerException && throwable.code == HTTP_FORBIDDEN
                                if (forbidden && (state().registrationStarted || !manager.hasVerifiedAccount())) {
                                    manager.clearCredentials()
                                    dispatch(Msg.CredentialsStateChanged(newState = CredentialsState.UNAUTHORIZED))
                                } else if (throwable is MissedRegistrationData || throwable.isUnauthorized) {
                                    dispatch(Msg.CredentialsStateChanged(newState = CredentialsState.UNAUTHORIZED))
                                } else {
                                    // The connection screen already explains this failure and offers retry.
                                    dispatch(Msg.CredentialsStateChanged(newState = CredentialsState.EXISTING_USER_CHECK_FAILED))
                                    return@unwrap
                                }
                                if (throwable !is MissedRegistrationData) publish(Label.ErrorCaught(throwable))
                            },
                        )
                    }
                }

                onIntent<Intent.OnCancelAuthClicked> {
                    if (!state().oauthFlowActive) return@onIntent
                    val pending = authJob ?: return@onIntent
                    val registering = state().registrationActive
                    authJob = null
                    pending.cancel()
                    launch {
                        pending.join()
                        withContext(ioContext) { manager.clearCredentials() }
                        if (registering) dispatch(Msg.RegistrationStarted())
                        dispatch(Msg.OAuthFlowStateChanged(active = false))
                    }
                }

                onIntent<Intent.OnTextInput> {
                    if (state().oauthFlowActive || state().credentialsState != CredentialsState.UNAUTHORIZED) return@onIntent
                    browserJob?.cancel()
                    dispatch(Msg.TextInput(text = it.text))
                    job?.cancel()
                    job = launch {
                        delay(manager.getTextInputEndDelay())

                        val address = ServerAddress.parse(state().userInput)
                        if (address != null) {
                            dispatch(Msg.ServerInfoLoadingStarted(address))

                            unwrap(
                                result = withContext(ioContext) { manager.getInstanceInfo(address.origin) },
                                onSuccess = { info: Instance ->
                                    dispatch(Msg.ServerInfoLoaded(info = info))
                                },
                                onError = { throwable: Throwable ->
                                    dispatch(Msg.ServerInfoLoadingFailed)
                                    publish(Label.ErrorCaught(throwable))
                                },
                            )
                        } else if ("/invite/" in state().userInput) {
                            dispatch(Msg.ServerInfoLoadingFailed)
                        }
                    }
                }

                onIntent<Intent.AuthorizationExpired> {
                    if (state().credentialsState == CredentialsState.AUTHORIZED) {
                        dispatch(Msg.CredentialsStateChanged(newState = CredentialsState.EXISTING_USER_CHECK_FAILED))
                    }
                }

                onIntent<Intent.OnRetryButtonClicked> {
                    if (state().oauthFlowActive || state().credentialsState != CredentialsState.EXISTING_USER_CHECK_FAILED) return@onIntent
                    dispatch(Msg.CredentialsStateChanged(newState = CredentialsState.RETRYING))
                    forward(Action.CheckCurrentCredentials(refreshInstance = true))
                }

                onIntent<Intent.OnAuthenticateButtonClicked> {
                    browserJob?.cancel()
                    if (state().canAuthenticate) forward(Action.Authenticate())
                }

                onIntent<Intent.OnRegisterClicked> {
                    val current = state()
                    if (!current.canAuthenticate || browserJob?.isActive == true) return@onIntent
                    val info = current.instanceInfo
                    if (info.registrationsOpen != true && current.inviteCode == null) return@onIntent
                    if (info.registrationOAuth) {
                        forward(Action.Authenticate(OAuthRegistration(current.inviteCode)))
                    } else {
                        dispatch(Msg.OpeningRegistration)
                        browserJob = launch {
                            val result = manager.openRegistration(current.instanceUrl, info, current.inviteCode)
                            ensureActive()
                            unwrap(
                                result = result,
                                onSuccess = { dispatch(Msg.RegistrationStarted(reopened = current.registrationStarted)) },
                                onError = { dispatch(Msg.BrowserFailed(registering = true)) },
                            )
                        }
                    }
                }

                onAction<Action.Authenticate> { action ->
                    val registering = action.registration != null
                    dispatch(Msg.OAuthFlowStateChanged(active = true, registering = registering))
                    val domain = state().instanceUrl.removePrefix("https://")
                    val instance = state().instanceInfo

                    authJob = launch {
                        unwrap(
                            result = withContext(ioContext) { manager.authenticate(domain, action.registration, instance) },
                            onSuccess = { isAuthorized: Boolean ->
                                if (registering) dispatch(Msg.RegistrationStarted())
                                if (isAuthorized) {
                                    dispatch(Msg.CredentialsStateChanged(newState = CredentialsState.NOT_CHECKED))
                                    forward(Action.CheckCurrentCredentials(refreshInstance = false))
                                } else {
                                    dispatch(Msg.OAuthFlowStateChanged(active = false))
                                }
                            },
                            // Browser exceptions may contain the entire request, including invitation and state.
                            onError = { dispatch(Msg.BrowserFailed(registering)) },
                        )
                    }
                }

                onIntent<Intent.ShowLearnMore> { dispatch(Msg.LearnMoreVisibilityChanged(visible = it.show)) }
            },
            reducer = { msg ->
                when (msg) {
                    is Msg.TextInput -> copy(
                        userInput = msg.text,
                        instanceUrl = "",
                        inviteCode = null,
                        registrationStarted = false,
                        browserNotice = null,
                        instanceInfoState = InstanceInfoState.IDLE,
                    )

                    is Msg.OpeningRegistration -> copy(browserNotice = null, browserAttempt = browserAttempt + 1)

                    is Msg.RegistrationStarted -> copy(
                        registrationStarted = true,
                        browserNotice = if (msg.reopened) BrowserNotice.REOPENED else null,
                    )

                    is Msg.BrowserFailed -> copy(
                        registrationActive = false,
                        oauthFlowActive = false,
                        browserNotice = if (msg.registering) BrowserNotice.REGISTRATION_FAILED else BrowserNotice.LOGIN_FAILED,
                    )

                    is Msg.ServerInfoLoadingStarted -> copy(
                        userInput = msg.address.display,
                        instanceUrl = msg.address.origin,
                        inviteCode = msg.address.inviteCode,
                        instanceInfoState = InstanceInfoState.LOADING,
                    )

                    is Msg.ServerInfoLoaded -> copy(
                        instanceInfo = msg.info,
                        instanceInfoState = if (msg.info.title.isNotEmpty()) {
                            InstanceInfoState.LOADED
                        } else {
                            InstanceInfoState.ERROR
                        },
                    )

                    is Msg.ServerInfoLoadingFailed -> copy(
                        instanceInfoState = InstanceInfoState.ERROR,
                        instanceInfo = Instance.empty(),
                    )

                    is Msg.LearnMoreVisibilityChanged -> copy(
                        learnMoreVisible = msg.visible,
                    )

                    is Msg.CredentialsStateChanged -> copy(
                        credentialsState = msg.newState,
                        focusAfterRetry = credentialsState == CredentialsState.RETRYING && msg.newState == CredentialsState.UNAUTHORIZED,
                        registrationActive = false,
                        oauthFlowActive = false,
                    )

                    is Msg.OAuthFlowStateChanged -> copy(
                        oauthFlowActive = msg.active,
                        browserNotice = null,
                        browserAttempt = if (msg.active) browserAttempt + 1 else browserAttempt,
                        registrationActive = msg.registering,
                    )
                }
            }
        ) {
            // The retained store may finish verification between Activity owners.
            private var delivered = false

            override fun consumeAuthorization(): Boolean {
                if (delivered || state.credentialsState != CredentialsState.AUTHORIZED) return false
                if (!verifiedSession()) {
                    accept(Intent.AuthorizationExpired)
                    return false
                }
                delivered = true
                return true
            }
        }

    private sealed interface Action {
        data class Authenticate(val registration: OAuthRegistration? = null) : Action
        data class CheckCurrentCredentials(val refreshInstance: Boolean) : Action
    }

    private sealed interface Msg {
        data class TextInput(val text: String) : Msg
        data class ServerInfoLoadingStarted(val address: ServerAddress) : Msg
        data object OpeningRegistration : Msg
        data class RegistrationStarted(val reopened: Boolean = false) : Msg
        data class BrowserFailed(val registering: Boolean) : Msg
        data class ServerInfoLoaded(val info: Instance) : Msg
        data object ServerInfoLoadingFailed : Msg
        data class LearnMoreVisibilityChanged(val visible: Boolean) : Msg
        data class CredentialsStateChanged(val newState: CredentialsState) : Msg
        data class OAuthFlowStateChanged(val active: Boolean, val registering: Boolean = false) : Msg
    }

    private companion object {
        const val HTTP_FORBIDDEN = 403
        val State.canAuthenticate: Boolean
            get() = !oauthFlowActive && credentialsState == CredentialsState.UNAUTHORIZED && instanceInfoState == InstanceInfoState.LOADED
    }
}

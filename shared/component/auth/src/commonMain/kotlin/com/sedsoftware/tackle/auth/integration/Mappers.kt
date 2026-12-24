package com.sedsoftware.tackle.auth.integration

import com.sedsoftware.tackle.auth.AuthComponent.Model
import com.sedsoftware.tackle.auth.model.InstanceInfoState
import com.sedsoftware.tackle.auth.store.AuthStore.State

internal val stateToModel: (State) -> Model = {
    Model(
        textInput = it.userInput,
        serverName = it.instanceInfo.title,
        serverDescription = it.instanceInfo.description,
        serverUsers = it.instanceInfo.activePerMonth,
        registrationsOpen = if (it.instanceInfoState == InstanceInfoState.LOADED) it.instanceInfo.registrationsOpen else null,
        hasInvitation = it.inviteCode != null,
        approvalRequired = it.instanceInfoState == InstanceInfoState.LOADED && it.instanceInfo.approvalRequired,
        registrationStarted = it.registrationStarted,
        registrationActive = it.registrationActive,
        browserNotice = it.browserNotice,
        browserAttempt = it.browserAttempt,
        credentialsState = it.credentialsState,
        focusAfterRetry = it.focusAfterRetry,
        isLoadingServerInfo = it.instanceInfoState == InstanceInfoState.LOADING,
        isServerInfoLoaded = it.instanceInfoState == InstanceInfoState.LOADED,
        isServerInfoError = it.instanceInfoState == InstanceInfoState.ERROR,
        isOauthFlowActive = it.oauthFlowActive,
        isLearnMoreVisible = it.learnMoreVisible,
    )
}

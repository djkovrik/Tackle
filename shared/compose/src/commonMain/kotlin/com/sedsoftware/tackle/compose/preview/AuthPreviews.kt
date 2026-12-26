package com.sedsoftware.tackle.compose.preview

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.auth.AuthComponent.BrowserNotice
import com.sedsoftware.tackle.auth.integration.AuthComponentPreview
import com.sedsoftware.tackle.auth.model.CredentialsState
import com.sedsoftware.tackle.compose.ui.auth.AuthContent
import com.sedsoftware.tackle.compose.ui.auth.content.ScreenLearnMore
import org.jetbrains.compose.ui.tooling.preview.Preview

@Preview
@Composable
private fun PreviewAuthSignIn() = ScreenPreview {
    AuthContent(AuthComponentPreview())
}

@Preview
@Composable
private fun PreviewAuthServerDetails() = ScreenPreview {
    AuthContent(AuthComponentPreview(textInput = "mastodon.social", isServerInfoLoaded = true))
}

@Preview
@Composable
private fun PreviewAuthRegistrationClosed() = ScreenPreview {
    AuthContent(AuthComponentPreview(textInput = "mastodon.social", isServerInfoLoaded = true, registrationsOpen = false))
}

@Preview
@Composable
private fun PreviewAuthRegistrationOpen() = ScreenPreview {
    AuthContent(AuthComponentPreview(textInput = "mastodon.social", isServerInfoLoaded = true, registrationsOpen = true))
}

@Preview
@Composable
private fun PreviewAuthRegistrationApproval() = ScreenPreview {
    AuthContent(
        AuthComponentPreview(
            textInput = "community.example",
            isServerInfoLoaded = true,
            registrationsOpen = true,
            approvalRequired = true,
        )
    )
}

@Preview
@Composable
private fun PreviewAuthRegistrationInvite() = ScreenPreview {
    AuthContent(
        AuthComponentPreview(
            textInput = "https://m.example/invite/code",
            isServerInfoLoaded = true,
            registrationsOpen = false,
            hasInvitation = true,
        )
    )
}

@Preview
@Composable
private fun PreviewAuthRegistrationPending() = ScreenPreview {
    AuthContent(
        AuthComponentPreview(
            textInput = "community.example",
            isServerInfoLoaded = true,
            registrationsOpen = true,
            registrationStarted = true,
        )
    )
}

@Preview
@Composable
private fun PreviewAuthRegistrationWaiting() = ScreenPreview {
    AuthContent(
        AuthComponentPreview(
            textInput = "community.example",
            isServerInfoLoaded = true,
            registrationsOpen = true,
            isOauthFlowActive = true,
            registrationActive = true,
        )
    )
}

@Preview
@Composable
private fun PreviewAuthWaiting() = ScreenPreview {
    AuthContent(AuthComponentPreview(textInput = "mastodon.social", isServerInfoLoaded = true, isOauthFlowActive = true))
}

@Preview
@Composable
private fun PreviewAuthConnectionFailed() = ScreenPreview {
    AuthContent(AuthComponentPreview(credentialsState = CredentialsState.EXISTING_USER_CHECK_FAILED))
}

@Preview
@Composable
private fun PreviewAuthSplash() = ScreenPreview {
    AuthContent(AuthComponentPreview(credentialsState = CredentialsState.NOT_CHECKED))
}

@Preview
@Composable
private fun PreviewAuthLearnMoreSheet() = SheetPreview {
    ScreenLearnMore(onJoinMastodonClick = AuthComponentPreview()::onJoinMastodonClick)
}

@Preview
@Composable
private fun PreviewCandidateAuthServerChecking() = ScreenPreview {
    AuthContent(AuthComponentPreview(textInput = "community.example", isLoadingServerInfo = true))
}

@Preview
@Composable
private fun PreviewCandidateAuthServerError() = ScreenPreview {
    AuthContent(AuthComponentPreview(textInput = "offline.example", isServerInfoError = true))
}

@Preview
@Composable
private fun PreviewCandidateAuthServerCompact() = ScreenPreview {
    AuthContent(
        AuthComponentPreview(textInput = "mastodon.social", isServerInfoLoaded = true, registrationsOpen = true),
        Modifier.height(456.dp),
    )
}

private const val AUTH_WIDTH = 320
private const val AUTH_SCALE = 1.6f

@Composable
private fun NarrowAuth(content: @Composable () -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val density = Density(constraints.maxWidth.toFloat() / AUTH_WIDTH, AUTH_SCALE)
        CompositionLocalProvider(LocalDensity provides density, content = content)
    }
}

@Composable
private fun NarrowServer(compact: Boolean = false, invitation: Boolean = false) = ScreenPreview {
    NarrowAuth {
        AuthContent(
            AuthComponentPreview(
                textInput = if (invitation) "https://community.example/invite/sample" else "",
                isServerInfoLoaded = invitation,
                registrationsOpen = false,
                hasInvitation = invitation,
            ),
            if (compact) Modifier.height(416.dp) else Modifier,
        )
    }
}

@Composable
private fun NarrowServerHelp() = SheetPreview {
    NarrowAuth { ScreenLearnMore() }
}

@Preview
@Composable
private fun PreviewCandidateAuthEntryRu160() = NarrowServer()

@Preview
@Composable
private fun PreviewCandidateAuthEntryEn160() = NarrowServer()

@Preview
@Composable
private fun PreviewCandidateAuthInviteRu160() = NarrowServer(invitation = true)

@Preview
@Composable
private fun PreviewCandidateAuthInviteEn160() = NarrowServer(invitation = true)

@Preview
@Composable
private fun PreviewCandidateAuthKeyboardRu160() = NarrowServer(compact = true)

@Preview
@Composable
private fun PreviewCandidateAuthKeyboardEn160() = NarrowServer(compact = true)

@Preview
@Composable
private fun PreviewCandidateAuthHelpRu160() = NarrowServerHelp()

@Preview
@Composable
private fun PreviewCandidateAuthHelpEn160() = NarrowServerHelp()

@Composable
private fun NarrowBrowser(register: Boolean) = ScreenPreview {
    NarrowAuth {
        AuthContent(
            AuthComponentPreview(
                textInput = if (register) "https://club.example/invite/sample" else "social.photography.community.northern-europe.example",
                hasInvitation = register,
                isServerInfoLoaded = true,
                isOauthFlowActive = true,
                registrationActive = register,
            ),
        )
    }
}

@Composable
private fun BrowserResult(notice: BrowserNotice) = ScreenPreview {
    AuthContent(
        AuthComponentPreview(
            textInput = "community.example",
            isServerInfoLoaded = true,
            registrationsOpen = true,
            registrationStarted = notice == BrowserNotice.REOPENED,
            browserNotice = notice,
        ),
    )
}

@Preview
@Composable
private fun PreviewCandidateAuthBrowserLoginRu160() = NarrowBrowser(register = false)

@Preview
@Composable
private fun PreviewCandidateAuthBrowserLoginEn160() = NarrowBrowser(register = false)

@Preview
@Composable
private fun PreviewCandidateAuthBrowserRegistrationRu160() = NarrowBrowser(register = true)

@Preview
@Composable
private fun PreviewCandidateAuthBrowserRegistrationEn160() = NarrowBrowser(register = true)

@Preview
@Composable
private fun PreviewCandidateAuthBrowserLoginFailed() = BrowserResult(BrowserNotice.LOGIN_FAILED)

@Preview
@Composable
private fun PreviewCandidateAuthBrowserRegistrationFailed() = BrowserResult(BrowserNotice.REGISTRATION_FAILED)

@Preview
@Composable
private fun PreviewCandidateAuthBrowserReopened() = BrowserResult(BrowserNotice.REOPENED)

@Composable
private fun StartupPreview(state: CredentialsState, compact: Boolean = false) = ScreenPreview {
    AuthContent(AuthComponentPreview(credentialsState = state), if (compact) Modifier.height(416.dp) else Modifier)
}

@Composable
private fun NarrowStartup(state: CredentialsState) = ScreenPreview {
    NarrowAuth { AuthContent(AuthComponentPreview(credentialsState = state)) }
}

@Preview
@Composable
private fun PreviewCandidateAuthSplashCompact() = StartupPreview(CredentialsState.NOT_CHECKED, compact = true)

@Preview
@Composable
private fun PreviewCandidateAuthSplashRu160() = NarrowStartup(CredentialsState.NOT_CHECKED)

@Preview
@Composable
private fun PreviewCandidateAuthSplashEn160() = NarrowStartup(CredentialsState.NOT_CHECKED)

@Preview
@Composable
private fun PreviewCandidateAuthConnectionFailedCompact() = StartupPreview(CredentialsState.EXISTING_USER_CHECK_FAILED, compact = true)

@Preview
@Composable
private fun PreviewCandidateAuthConnectionFailedRu160() = NarrowStartup(CredentialsState.EXISTING_USER_CHECK_FAILED)

@Preview
@Composable
private fun PreviewCandidateAuthConnectionFailedEn160() = NarrowStartup(CredentialsState.EXISTING_USER_CHECK_FAILED)

@Preview
@Composable
private fun PreviewCandidateAuthRetrying() = StartupPreview(CredentialsState.RETRYING)

@Preview
@Composable
private fun PreviewCandidateAuthRetryingCompact() = StartupPreview(CredentialsState.RETRYING, compact = true)

@Preview
@Composable
private fun PreviewCandidateAuthRetryingRu160() = NarrowStartup(CredentialsState.RETRYING)

@Preview
@Composable
private fun PreviewCandidateAuthRetryingEn160() = NarrowStartup(CredentialsState.RETRYING)

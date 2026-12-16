package com.sedsoftware.tackle.compose.preview

import androidx.compose.runtime.Composable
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

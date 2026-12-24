package com.sedsoftware.tackle.compose.ui.auth

import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import com.arkivanov.decompose.extensions.compose.subscribeAsState
import com.sedsoftware.tackle.auth.AuthComponent
import com.sedsoftware.tackle.auth.integration.AuthComponentPreview
import com.sedsoftware.tackle.auth.model.CredentialsState
import com.sedsoftware.tackle.compose.core.BackHandler
import com.sedsoftware.tackle.compose.theme.TackleScreenPreview
import com.sedsoftware.tackle.compose.ui.auth.content.ScreenAuthorize
import com.sedsoftware.tackle.compose.ui.auth.content.ScreenFailedToConnect
import com.sedsoftware.tackle.compose.ui.auth.content.ScreenGenericSplash
import org.jetbrains.compose.ui.tooling.preview.Preview

@Composable
internal fun AuthContent(
    component: AuthComponent,
    modifier: Modifier = Modifier,
) {
    val model = component.model.subscribeAsState().value
    BackHandler(backHandler = component.backHandler, isEnabled = model.isLearnMoreVisible) {
        component.onHideLearnMore()
    }

    when (model.credentialsState) {
        CredentialsState.UNAUTHORIZED -> {
            ScreenAuthorize(component, model, modifier, focusOnEntry = model.focusAfterRetry)
        }

        CredentialsState.EXISTING_USER_CHECK_FAILED,
        CredentialsState.RETRYING -> {
            val visit = component.visit.subscribeAsState().value
            key(visit) {
                ScreenFailedToConnect(
                    modifier = modifier,
                    isRetrying = model.credentialsState == CredentialsState.RETRYING,
                    onRetryClick = {
                        if (visit.active && component.visit.value === visit && component.model.value == model) {
                            component.onRetryButtonClick()
                        }
                    },
                )
            }
        }

        CredentialsState.NOT_CHECKED,
        CredentialsState.AUTHORIZED -> {
            ScreenGenericSplash(modifier)
        }
    }
}

@Preview
@Composable
private fun PreviewAuthContentIdleLight() {
    TackleScreenPreview {
        AuthContent(
            component = AuthComponentPreview()
        )
    }
}

@Preview
@Composable
private fun PreviewAuthContentIdleDark() {
    TackleScreenPreview(darkTheme = true) {
        AuthContent(
            component = AuthComponentPreview()
        )
    }
}

@Preview
@Composable
private fun PreviewAuthContentWithServerLight() {
    TackleScreenPreview {
        AuthContent(
            component = AuthComponentPreview(
                textInput = "mastodon.social",
                isServerInfoLoaded = true,
            )
        )
    }
}

@Preview
@Composable
private fun PreviewAuthContentWithServerDark() {
    TackleScreenPreview(darkTheme = true) {
        AuthContent(
            component = AuthComponentPreview(
                textInput = "mastodon.social",
                isServerInfoLoaded = true,
            )
        )
    }
}

@Preview
@Composable
private fun PreviewAuthContentCredentialsFailedLight() {
    TackleScreenPreview {
        AuthContent(
            component = AuthComponentPreview(
                textInput = "mastodon.social",
                isServerInfoLoaded = true,
                credentialsState = CredentialsState.EXISTING_USER_CHECK_FAILED,
            )
        )
    }
}

@Preview
@Composable
private fun PreviewAuthContentCredentialsFailedDark() {
    TackleScreenPreview(darkTheme = true) {
        AuthContent(
            component = AuthComponentPreview(
                textInput = "mastodon.social",
                isServerInfoLoaded = true,
                credentialsState = CredentialsState.EXISTING_USER_CHECK_FAILED,
            )
        )
    }
}

@Preview
@Composable
private fun PreviewAuthContentCredentialsRetryingLight() {
    TackleScreenPreview {
        AuthContent(
            component = AuthComponentPreview(
                textInput = "mastodon.social",
                isServerInfoLoaded = true,
                credentialsState = CredentialsState.RETRYING,
            )
        )
    }
}

@Preview
@Composable
private fun PreviewAuthContentCredentialsRetryingDark() {
    TackleScreenPreview(darkTheme = true) {
        AuthContent(
            component = AuthComponentPreview(
                textInput = "mastodon.social",
                isServerInfoLoaded = true,
                credentialsState = CredentialsState.RETRYING,
            )
        )
    }
}

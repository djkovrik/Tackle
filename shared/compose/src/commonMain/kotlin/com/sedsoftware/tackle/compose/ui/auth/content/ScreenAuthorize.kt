package com.sedsoftware.tackle.compose.ui.auth.content

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.SoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.auth.AuthComponent
import com.sedsoftware.tackle.compose.custom.LoadingDotsText
import com.sedsoftware.tackle.compose.widget.TackleButton
import com.sedsoftware.tackle.compose.widget.TackleTextField
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.app_label
import tackle.shared.compose.generated.resources.auth_cancel
import tackle.shared.compose.generated.resources.auth_existing_account
import tackle.shared.compose.generated.resources.auth_learn_more
import tackle.shared.compose.generated.resources.auth_logo
import tackle.shared.compose.generated.resources.auth_register
import tackle.shared.compose.generated.resources.auth_register_invite
import tackle.shared.compose.generated.resources.auth_register_retry
import tackle.shared.compose.generated.resources.auth_registration_approval
import tackle.shared.compose.generated.resources.auth_registration_cancel
import tackle.shared.compose.generated.resources.auth_registration_closed
import tackle.shared.compose.generated.resources.auth_registration_pending
import tackle.shared.compose.generated.resources.auth_registration_waiting
import tackle.shared.compose.generated.resources.auth_server_address
import tackle.shared.compose.generated.resources.auth_server_address_wrong
import tackle.shared.compose.generated.resources.auth_server_info_fetch
import tackle.shared.compose.generated.resources.auth_server_recommended
import tackle.shared.compose.generated.resources.auth_waiting
import tackle.shared.compose.generated.resources.default_server

@Composable
internal fun ScreenAuthorize(
    model: AuthComponent.Model,
    modifier: Modifier = Modifier,
    onTextInput: (String) -> Unit = {},
    onLearnMoreClick: () -> Unit = {},
    onAuthenticateClick: () -> Unit = {},
    onRegisterClick: () -> Unit = {},
    onCancelAuthClick: () -> Unit = {},
) {
    val focusManager: FocusManager = LocalFocusManager.current
    val keyboardController: SoftwareKeyboardController? = LocalSoftwareKeyboardController.current
    val clearFocus = remember { { focusManager.clearFocus() } }
    val hideKeyboard = remember { { keyboardController?.hide() } }
    val defaultServer: String = stringResource(resource = Res.string.default_server)
    val canRegister = model.isServerInfoLoaded && (model.registrationsOpen == true || model.hasInvitation)

    Column(modifier = modifier.fillMaxSize()) {
        Column(
            verticalArrangement = Arrangement.SpaceEvenly,
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxWidth()
                .weight(weight = 0.5f)
        ) {
            Text(
                text = stringResource(resource = Res.string.app_label),
                color = MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.headlineLarge,
                modifier = Modifier.padding(all = 32.dp),
            )

            Image(
                painter = painterResource(resource = Res.drawable.auth_logo),
                contentDescription = null,
                contentScale = ContentScale.FillBounds,
                modifier = Modifier.size(size = 128.dp),
            )
        }

        if (model.isOauthFlowActive) {
            AwaitingSignIn(model, onCancelAuthClick, Modifier.weight(weight = 0.5f))
            return@Column
        }

        ScrollableAuthForm(modifier = Modifier.weight(weight = if (canRegister) 0.75f else 0.5f)) {
            Column(modifier = Modifier.width(width = inputAndInfoWidth)) {
                TackleTextField(
                    value = model.textInput,
                    onValueChange = onTextInput,
                    singleLine = true,
                    isError = model.isServerInfoError,
                    label = {
                        Text(
                            text = if (!model.isServerInfoError) {
                                stringResource(resource = Res.string.auth_server_address)
                            } else {
                                stringResource(resource = Res.string.auth_server_address_wrong)
                            },
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier
                                .background(color = MaterialTheme.colorScheme.background)
                                .padding(horizontal = 8.dp)
                        )
                    },
                    keyboardOptions = KeyboardOptions(
                        autoCorrectEnabled = false,
                        imeAction = ImeAction.Done
                    ),
                    keyboardActions = KeyboardActions(
                        onDone = {
                            clearFocus.invoke()
                            hideKeyboard.invoke()
                        }
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                )

                Row(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = stringResource(resource = Res.string.auth_server_recommended),
                        color = MaterialTheme.colorScheme.secondary,
                        style = MaterialTheme.typography.labelLarge,
                        textAlign = TextAlign.Left,
                        modifier = Modifier
                            .padding(all = 8.dp)
                            .weight(weight = 0.5f)
                            .clickable(onClick = { onTextInput.invoke(defaultServer) }),
                    )

                    Text(
                        text = stringResource(resource = Res.string.auth_learn_more),
                        color = MaterialTheme.colorScheme.secondary,
                        style = MaterialTheme.typography.labelLarge,
                        textAlign = TextAlign.Right,
                        modifier = Modifier
                            .padding(all = 8.dp)
                            .weight(weight = 0.5f)
                            .clickable(onClick = onLearnMoreClick),
                    )
                }
            }

            AnimatedVisibility(visible = model.isLoadingServerInfo) {
                LoadingDotsText(
                    text = stringResource(resource = Res.string.auth_server_info_fetch),
                    color = MaterialTheme.colorScheme.secondary,
                )
            }

            AnimatedVisibility(visible = model.isServerInfoLoaded) {
                if (model.isServerInfoLoaded) {
                    hideKeyboard.invoke()
                    clearFocus.invoke()
                }

                ServerInfo(
                    name = model.serverName,
                    description = model.serverDescription,
                    modifier = Modifier
                        .width(width = inputAndInfoWidth)
                        .padding(vertical = 8.dp),
                )
            }

            if (model.isServerInfoLoaded) RegistrationNotice(model)

            Spacer(modifier = Modifier.weight(weight = 1f))

            if (canRegister) {
                TextButton(onClick = onRegisterClick) {
                    val label = when {
                        model.registrationStarted -> Res.string.auth_register_retry
                        model.hasInvitation -> Res.string.auth_register_invite
                        else -> Res.string.auth_register
                    }
                    Text(text = stringResource(label))
                }
            }

            TackleButton(
                text = stringResource(resource = Res.string.auth_existing_account),
                enabled = model.isServerInfoLoaded,
                onClick = onAuthenticateClick,
                modifier = Modifier
                    .padding(all = 16.dp)
                    .navigationBarsPadding(),
            )
        }
    }
}

@Composable
private fun RegistrationNotice(model: AuthComponent.Model) {
    val notice = when {
        model.registrationStarted -> Res.string.auth_registration_pending
        model.registrationsOpen == false && !model.hasInvitation -> Res.string.auth_registration_closed
        model.approvalRequired -> Res.string.auth_registration_approval
        else -> return
    }
    Text(
        text = stringResource(notice),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        style = MaterialTheme.typography.bodyMedium,
        modifier = Modifier.width(inputAndInfoWidth).padding(horizontal = 16.dp),
    )
}

@Composable
private fun ScrollableAuthForm(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .heightIn(min = maxHeight)
                .padding(top = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            content = content,
        )
    }
}

@Composable
private fun AwaitingSignIn(model: AuthComponent.Model, onCancel: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.fillMaxWidth().navigationBarsPadding().verticalScroll(rememberScrollState()).padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            text = stringResource(if (model.registrationActive) Res.string.auth_registration_waiting else Res.string.auth_waiting),
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
        )
        Text(text = model.textInput, color = MaterialTheme.colorScheme.secondary, textAlign = TextAlign.Center)
        TackleButton(
            text = stringResource(if (model.registrationActive) Res.string.auth_registration_cancel else Res.string.auth_cancel),
            onClick = onCancel,
        )
    }
}

private val inputAndInfoWidth = 320.dp

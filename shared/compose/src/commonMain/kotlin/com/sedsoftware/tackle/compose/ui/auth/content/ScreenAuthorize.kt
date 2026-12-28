package com.sedsoftware.tackle.compose.ui.auth.content

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.arkivanov.decompose.extensions.compose.subscribeAsState
import com.sedsoftware.tackle.auth.AuthComponent
import com.sedsoftware.tackle.auth.AuthComponent.BrowserNotice
import com.sedsoftware.tackle.auth.domain.serverDisplayDomain
import com.sedsoftware.tackle.compose.core.BackHandler
import com.sedsoftware.tackle.compose.ui.preferences.PublicDocuments
import com.sedsoftware.tackle.compose.designsystem.control.ButtonPriority
import com.sedsoftware.tackle.compose.designsystem.control.ButtonSize
import com.sedsoftware.tackle.compose.designsystem.control.MulberryButton
import com.sedsoftware.tackle.compose.designsystem.control.MulberryTextField
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasGlyph
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasIcon
import com.sedsoftware.tackle.compose.designsystem.icon.SparkIllustration
import com.sedsoftware.tackle.compose.designsystem.theme.MulberryTheme
import com.sedsoftware.tackle.compose.designsystem.theme.TackleShapes
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.app_label
import tackle.shared.compose.generated.resources.auth_browser_login_failed
import tackle.shared.compose.generated.resources.auth_browser_login_hint
import tackle.shared.compose.generated.resources.auth_browser_registration_failed
import tackle.shared.compose.generated.resources.auth_browser_registration_hint
import tackle.shared.compose.generated.resources.auth_browser_reopened
import tackle.shared.compose.generated.resources.auth_cancel
import tackle.shared.compose.generated.resources.auth_clear
import tackle.shared.compose.generated.resources.auth_existing_account
import tackle.shared.compose.generated.resources.auth_instruction
import tackle.shared.compose.generated.resources.auth_invited
import tackle.shared.compose.generated.resources.auth_learn_more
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
import tackle.shared.compose.generated.resources.auth_sign_in_title
import tackle.shared.compose.generated.resources.auth_waiting
import tackle.shared.compose.generated.resources.default_server
import kotlin.math.roundToInt

@Composable
internal fun ScreenAuthorize(
    component: AuthComponent,
    model: AuthComponent.Model,
    modifier: Modifier = Modifier,
    focusOnEntry: Boolean = false,
) {
    MulberryTheme {
        val heading = remember(component) { FocusRequester() }
        val visit = component.visit.subscribeAsState().value
        val waiting = model.isOauthFlowActive
        val help = remember(component) { FocusRequester() }
        val keyboard = LocalSoftwareKeyboardController.current
        val focus = LocalFocusManager.current
        var restore by remember(component) { mutableStateOf(false) }
        val ime = WindowInsets.ime.getBottom(LocalDensity.current) > 0
        BoxWithConstraints(
            modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).safeDrawingPadding(),
            contentAlignment = Alignment.TopCenter,
        ) {
            val compact = ime || maxHeight < 560.dp
            key(waiting) {
                Column(
                    Modifier.widthIn(max = 480.dp).fillMaxWidth().verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp, vertical = if (compact) 12.dp else 32.dp),
                ) {
                    SignInHeader(compact)
                    if (waiting) {
                        AwaitingSignIn(component, model, heading)
                    } else {
                        SignInTitle(heading)
                        ServerForm(component, model, help)
                        PublicDocuments()
                    }
                }
            }
        }
        if (focusOnEntry) {
            LaunchedEffect(component) {
                withFrameNanos { }
                if (component.visit.value.active) heading.requestFocus()
            }
        }
        LaunchedEffect(component, waiting, model.browserAttempt, visit) {
            val browserScreen = model.browserAttempt > 0 && (waiting || model.isServerInfoLoaded)
            if (visit.active && !model.isLearnMoreVisible && browserScreen) {
                keyboard?.hide()
                withFrameNanos { }
                heading.requestFocus()
            }
        }
        if (model.isLearnMoreVisible) {
            LaunchedEffect(component) {
                restore = true
                focus.clearFocus()
                keyboard?.hide()
            }
            ServerHelpSheet(component)
        } else if (restore) {
            LaunchedEffect(component) {
                withFrameNanos { }
                help.requestFocus()
                restore = false
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SignInHeader(compact: Boolean) = Column {
    val type = MaterialTheme.typography
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 12.dp),
        modifier = Modifier.padding(bottom = if (compact) 8.dp else 20.dp),
    ) {
        SparkIllustration(Modifier.testTag("auth-spark").size(if (compact) 48.dp else 96.dp))
        Text(
            stringResource(Res.string.app_label),
            Modifier.align(Alignment.CenterVertically),
            color = MaterialTheme.colorScheme.primary,
            style = if (compact) type.titleLarge else type.headlineMedium,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
private fun SignInTitle(target: FocusRequester) = Column {
    val type = MaterialTheme.typography
    Text(
        stringResource(Res.string.auth_sign_in_title),
        Modifier.testTag("auth-title").focusRequester(target).focusable().semantics { heading() },
        style = type.headlineSmall,
        fontWeight = FontWeight.SemiBold,
    )
    Text(stringResource(Res.string.auth_instruction), Modifier.padding(top = 8.dp, bottom = 16.dp), style = type.bodyMedium)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ServerForm(component: AuthComponent, model: AuthComponent.Model, help: FocusRequester) = Column {
    val visit = component.visit.subscribeAsState().value
    val field = remember { FocusRequester() }
    val recommended = stringResource(Res.string.default_server)
    val domain = serverDisplayDomain(model.textInput)
    val loaded = model.hasDetails(domain)
    val disclosure = remember(component, domain) { ServerDisclosure() }
    // Editing a URL or invitation can invalidate the response without changing its display domain.
    if (!loaded) SideEffect { disclosure.expanded = false }
    val progress = disclosure.progress(loaded)
    val alpha = serverAlpha(loaded, disclosure)
    var rejected by remember(component) { mutableStateOf(false) }
    var attached by remember(component, model) { mutableStateOf(true) }
    DisposableEffect(component, model) { onDispose { attached = false } }

    fun available() = attached && visit.active && component.visit.value === visit && !model.isLearnMoreVisible
    fun current() = available() && component.model.value == model

    fun replace(value: String) {
        if (!current()) return
        rejected = false
        component.onTextInput(value)
        field.requestFocus()
    }

    // A rejected paste may leave the model unchanged. Drop the field's internal
    // editing buffer too, so a second paste cannot retain private text in semantics.
    var reset by remember(component) { mutableStateOf<Any?>(null) }
    val buffer = reset
    key(buffer) {
        AddressField(model, field, rejected, disclosure, onClear = { replace("") }) { value ->
            if (reset === buffer && available() && !component.model.value.isLearnMoreVisible) {
                val input = value.normalizeScheme()
                rejected = serverDisplayDomain(input) == null && input.isUnsafeAddress()
                if (rejected) reset = Any()
                component.onTextInput(if (rejected) "" else input)
            }
        }
        if (rejected) LaunchedEffect(Unit) { field.requestFocus() }
    }
    ServerSuggestions(
        recommended, domain, loaded && !model.hasInvitation, disclosure, progress, help,
        onRecommend = { replace(recommended) },
        onHelp = { if (current()) component.onShowLearnMore() },
    )
    Column(Modifier.revealHeight { progress.value.coerceAtMost(1f) }.graphicsLayer { this.alpha = alpha.value }) {
        if (loaded) key(model.textInput) {
            Column(Modifier.padding(top = 12.dp)) {
                ServerInfo(domain.orEmpty(), model.serverDescription, disclosure, progress, model.serverName)
                RegistrationNotice(model)
            }
        }
    }
    Column {
        key(model.textInput, loaded, visit, model.browserAttempt) {
            MulberryButton(
                stringResource(Res.string.auth_existing_account),
                { if (current()) component.onAuthenticateClick() },
                Modifier.padding(top = 24.dp).fillMaxWidth().testTag("auth-login").cancelMovedPress(progress),
                enabled = loaded,
            )
            if (loaded && model.registrationAvailable) {
                MulberryButton(
                    stringResource(model.registrationLabel()), { if (current()) component.onRegisterClick() },
                    Modifier.fillMaxWidth().testTag("auth-register").cancelMovedPress(progress), priority = ButtonPriority.Text,
                )
            }
        }
    }
}

@Composable
private fun ServerSuggestions(
    recommended: String,
    domain: String?,
    keepLoadingSpace: Boolean,
    disclosure: ServerDisclosure,
    progress: androidx.compose.runtime.State<Float>,
    help: FocusRequester,
    onRecommend: () -> Unit,
    onHelp: () -> Unit,
) = Column {
    // Preserve the loading label's space at the handoff, then release it with the same clock.
    if (keepLoadingSpace) {
        Spacer(Modifier.layout { _, _ ->
            layout(0, (disclosure.loadingHeight * (1f - progress.value).coerceAtLeast(0f)).roundToInt()) {}
        })
    }
    FlowRow(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        if (!recommended.equals(domain, ignoreCase = true)) {
            MulberryButton(
                recommended, onRecommend, Modifier.testTag("auth-recommend").cancelMovedPress(progress),
                priority = ButtonPriority.Text, size = ButtonSize.Compact,
            )
        }
        MulberryButton(
            stringResource(Res.string.auth_learn_more),
            onHelp,
            Modifier.testTag("auth-help").focusRequester(help).cancelMovedPress(progress),
            priority = ButtonPriority.Text, size = ButtonSize.Compact,
        )
    }
}

private fun AuthComponent.Model.hasDetails(domain: String?) =
    domain != null && isServerInfoLoaded && !isServerInfoError

private val AuthComponent.Model.registrationAvailable: Boolean
    get() = registrationsOpen == true || hasInvitation

private fun AuthComponent.Model.registrationLabel() = when {
    registrationStarted -> Res.string.auth_register_retry
    hasInvitation -> Res.string.auth_register_invite
    else -> Res.string.auth_register
}

private fun String.normalizeScheme(): String {
    val text = trim()
    return when {
        text.startsWith("https://", ignoreCase = true) -> "https://" + text.substringAfter("://")
        text.startsWith("http://", ignoreCase = true) -> "http://" + text.substringAfter("://")
        else -> this
    }
}

private val partialHandle = Regex("""@?[\w.-]*@[\w.-]*""")

private val incompleteOrigin = Regex("""(?:https?://)?[\w.-]+(?::\d{0,5})?/?""")

private fun String.isUnsafeAddress(): Boolean {
    val text = trim()
    if ("https://".startsWith(text, true) || "http://".startsWith(text, true) || partialHandle.matches(text)) return false
    val port = text.removeSuffix("/").substringAfterLast(':', "").toIntOrNull()
    return !incompleteOrigin.matches(text) || (port != null && port > MAX_PORT)
}

private const val MAX_PORT = 65535

@Composable
private fun AddressField(
    model: AuthComponent.Model,
    field: FocusRequester,
    rejected: Boolean,
    disclosure: ServerDisclosure,
    onClear: () -> Unit,
    onEdit: (String) -> Unit,
) = Column {
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val invited = "/invite/" in model.textInput
    var done by remember(model.textInput) { mutableStateOf(false) }
    val incomplete = done && model.textInput.isNotBlank() && serverDisplayDomain(model.textInput) == null
    val failed = rejected || model.isServerInfoError || incomplete
    val clear = stringResource(Res.string.auth_clear)
    // Keep the original invitation solely in Auth. Even unmerged editable semantics get just the domain.
    MulberryTextField(
        value = if (invited) serverDisplayDomain(model.textInput).orEmpty() else model.textInput,
        onValueChange = onEdit,
        label = stringResource(Res.string.auth_server_address),
        modifier = Modifier.testTag("auth-address").focusRequester(field),
        placeholder = "example.social",
        errorMessage = if (failed) stringResource(Res.string.auth_server_address_wrong) else null,
        keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = {
            done = true
            focus.clearFocus()
            keyboard?.hide()
        }),
        trailingIcon = if (model.textInput.isEmpty() && !rejected) null else {
            @Composable {
                IconButton(onClear, Modifier.size(48.dp).testTag("auth-clear").semantics { contentDescription = clear }) {
                    AtlasGlyph(AtlasIcon.ATTACHMENT_CANCEL)
                }
            }
        },
    )
    val status = when {
        model.isLoadingServerInfo -> Res.string.auth_server_info_fetch
        invited && !failed -> Res.string.auth_invited
        else -> null
    }
    if (status != null) {
        Text(
            stringResource(status),
            Modifier.semantics { liveRegion = LiveRegionMode.Polite }.onSizeChanged {
                if (model.isLoadingServerInfo) disclosure.loadingHeight = it.height
            }.padding(top = 8.dp),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun RegistrationNotice(model: AuthComponent.Model) = Column {
    model.browserNotice?.let { notice ->
        val label = when (notice) {
            BrowserNotice.LOGIN_FAILED -> Res.string.auth_browser_login_failed
            BrowserNotice.REGISTRATION_FAILED -> Res.string.auth_browser_registration_failed
            BrowserNotice.REOPENED -> Res.string.auth_browser_reopened
        }
        val failure = notice != BrowserNotice.REOPENED
        Text(
            stringResource(label),
            Modifier.padding(top = 12.dp).testTag("auth-browser-status").semantics {
                liveRegion = if (failure) LiveRegionMode.Assertive else LiveRegionMode.Polite
            },
            color = if (failure) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium,
        )
    }
    val notice = when {
        model.registrationStarted -> Res.string.auth_registration_pending
        model.registrationsOpen == false && !model.hasInvitation -> Res.string.auth_registration_closed
        model.approvalRequired -> Res.string.auth_registration_approval
        else -> return@Column
    }
    Text(
        text = stringResource(notice),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        style = MaterialTheme.typography.bodyMedium,
        modifier = Modifier.padding(top = 12.dp).testTag("auth-notice").semantics { liveRegion = LiveRegionMode.Polite },
    )
}

@Composable
private fun AwaitingSignIn(component: AuthComponent, model: AuthComponent.Model, target: FocusRequester) {
    val visit = component.visit.subscribeAsState().value
    val registering = model.registrationActive
    val colors = MaterialTheme.colorScheme
    fun cancel() {
        if (visit.active && component.visit.value === visit && component.model.value == model) component.onCancelAuthClick()
    }
    key(visit, model.browserAttempt) { BackHandler(component.backHandler, visit.active, ::cancel) }
    Column(
        Modifier.fillMaxWidth().onPreviewKeyEvent {
            if (it.key != Key.Escape) return@onPreviewKeyEvent false
            if (it.type == KeyEventType.KeyUp) cancel()
            true
        },
    ) {
        Text(
            stringResource(if (registering) Res.string.auth_registration_waiting else Res.string.auth_waiting),
            Modifier.testTag("auth-waiting").focusRequester(target).focusable().semantics { heading() },
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.SemiBold,
        )
        Text(
            serverDisplayDomain(model.textInput).orEmpty().lowercase(),
            Modifier.padding(top = 16.dp, bottom = 8.dp).testTag("auth-domain"),
            color = colors.primary,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.SemiBold,
        )
        Text(
            stringResource(if (registering) Res.string.auth_browser_registration_hint else Res.string.auth_browser_login_hint),
            style = MaterialTheme.typography.bodyMedium,
        )
        key(visit, model.browserAttempt) {
            MulberryButton(
                stringResource(if (registering) Res.string.auth_registration_cancel else Res.string.auth_cancel),
                ::cancel,
                Modifier.padding(top = 24.dp).fillMaxWidth().testTag("auth-cancel").border(1.dp, colors.primary, TackleShapes.control),
                priority = ButtonPriority.Text,
            )
        }
    }
}

package com.sedsoftware.tackle.compose.preview

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.arkivanov.decompose.value.MutableValue
import com.sedsoftware.tackle.compose.designsystem.theme.MulberryTheme
import com.sedsoftware.tackle.compose.ui.preferences.AdConsentPrompt
import com.sedsoftware.tackle.compose.ui.preferences.LocalAdConsent
import com.sedsoftware.tackle.compose.ui.preferences.PrivacyContent
import com.sedsoftware.tackle.compose.ui.preferences.PrivacyPrompt
import com.sedsoftware.tackle.profile.preferences.PreferencesComponent
import com.sedsoftware.tackle.profile.preferences.integration.PreferencesComponentPreview
import com.sedsoftware.tackle.root.PrivacyComponent
import com.sedsoftware.tackle.root.PrivacyComponent.Action
import com.sedsoftware.tackle.root.PrivacyComponent.Model
import com.sedsoftware.tackle.root.PrivacyComponent.Stage
import org.jetbrains.compose.ui.tooling.preview.Preview

private class PrivacyPreview(stage: Stage, account: PreferencesComponent.Model) : PrivacyComponent {
    override val model = MutableValue(Model("mastodon.social", stage, cacheBytes = 18_500_000L, android = true))
    override val preferences = PreferencesComponentPreview(account)
    override fun onAction(action: Action) = Unit
}

@Composable
internal fun PrivacyScene(
    stage: Stage = Stage.IDLE,
    account: PreferencesComponent.Model = PreferencesComponent.Model("@alex@mastodon.social"),
) = MulberryTheme {
    val prompt = stage == Stage.CONFIRM_DEVICE || stage == Stage.CONFIRM_ACCOUNT || stage == Stage.MAIL_FAILED
    val component = PrivacyPreview(if (prompt) Stage.IDLE else stage, account)
    PrivacyContent(component) {}
    if (prompt) {
        Box(
            Modifier.fillMaxSize().background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.32f)),
            contentAlignment = Alignment.Center,
        ) { PrivacyPrompt(component.model.value.copy(stage = stage)) {} }
    }
}

@Preview
@Composable
private fun PreviewPrivacy() = ScreenPreview { PrivacyScene() }

@Preview
@Composable
private fun PreviewPrivacyDevice() = ScreenPreview { PrivacyScene(Stage.CONFIRM_DEVICE) }

@Preview
@Composable
private fun PreviewPrivacyAccount() = ScreenPreview { PrivacyScene(Stage.CONFIRM_ACCOUNT) }

@Preview
@Composable
private fun PreviewPrivacyMailFallback() = ScreenPreview { PrivacyScene(Stage.MAIL_FAILED) }

@Preview
@Composable
private fun PreviewPrivacyDeleting() = ScreenPreview { PrivacyScene(Stage.DELETING) }

@Preview
@Composable
private fun PreviewPrivacyPartial() = ScreenPreview { PrivacyScene(Stage.PARTIAL) }

@Preview
@Composable
private fun PreviewPrivacyLocalFailure() = ScreenPreview { PrivacyScene(Stage.LOCAL_FAILED) }

@Preview
@Composable
private fun PreviewPrivacyDeviceRu160() = PreferencesNarrow { PrivacyScene(Stage.CONFIRM_DEVICE) }

@Preview
@Composable
private fun PreviewPrivacyRu160() = PreferencesNarrow { PrivacyScene() }

@Composable
private fun AdConsentScene() = MulberryTheme {
    Box(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)
            .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.32f)),
        contentAlignment = Alignment.Center,
    ) { AdConsentPrompt({}, {}, {}) }
}

@Preview
@Composable
private fun PreviewAdConsent() = ScreenPreview { AdConsentScene() }

@Preview
@Composable
private fun PreviewAdConsentRu160() = PreferencesNarrow { AdConsentScene() }

@Preview
@Composable
private fun PreviewAdConsentSettings() = ScreenPreview {
    CompositionLocalProvider(LocalAdConsent provides {}) { PrivacyScene() }
}

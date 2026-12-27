package com.sedsoftware.tackle.compose.preview

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import com.sedsoftware.tackle.compose.designsystem.theme.MulberryTheme
import com.sedsoftware.tackle.compose.ui.preferences.CachePrompt
import com.sedsoftware.tackle.compose.ui.preferences.CrashReportPrompt
import com.sedsoftware.tackle.compose.ui.preferences.ImageCache
import com.sedsoftware.tackle.compose.ui.preferences.PreferencesContent
import com.sedsoftware.tackle.profile.preferences.PreferencesComponent.Model
import com.sedsoftware.tackle.profile.preferences.integration.PreferencesComponentPreview
import org.jetbrains.compose.ui.tooling.preview.Preview

private val preferences = Model(accountLabel = "@alex@mastodon.social")

@Composable
private fun PreferencesPreview(model: Model) = ScreenPreview {
    PreferencesContent(PreferencesComponentPreview(model)) {}
}

@Preview
@Composable
private fun PreviewPreferences() = PreferencesPreview(preferences)

@Preview
@Composable
private fun PreviewPreferencesBusy() = PreferencesPreview(preferences.copy(loading = true, clearing = true))

@Preview
@Composable
private fun PreviewPreferencesErrors() = PreferencesPreview(preferences.copy(loadFailed = true, clearFailed = true))

@Preview
@Composable
private fun PreviewPreferencesCleared() = PreferencesPreview(preferences.copy(useServerPreferences = false, cleared = true))

private val longAddress = preferences.copy(
    accountLabel = "@alexandra_photography@community.social.photographers.example.org",
    loadFailed = true,
)
private val cacheFailure = preferences.copy(loading = true, clearFailed = true)

@Composable
private fun PreferencesNarrow(content: @Composable () -> Unit) = ScreenPreview {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val density = Density(constraints.maxWidth.toFloat() / 320, 1.6f)
        CompositionLocalProvider(LocalDensity provides density) { content() }
    }
}

// Capture the lower section separately so that its action is visible at large font sizes.
@Composable
private fun DevicePreview(model: Model) = MulberryTheme {
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).verticalScroll(rememberScrollState())) {
        ImageCache(model) {}
    }
}

@Composable
private fun ClearPromptPreview() = MulberryTheme {
    // Paparazzi captures only one window. Draw the production dialog body over its source.
    Box(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.32f)),
        contentAlignment = Alignment.Center,
    ) { CachePrompt({}, {}) }
}

@Preview
@Composable
private fun PreviewCandidatePreferencesLoadFailed() = PreferencesPreview(preferences.copy(loadFailed = true, clearing = true))

@Preview
@Composable
private fun PreviewCandidatePreferencesCacheFailed() = PreferencesPreview(cacheFailure)

@Preview
@Composable
private fun PreviewCandidatePreferencesConfirm() = ScreenPreview {
    PreferencesContent(PreferencesComponentPreview(preferences)) {}
    ClearPromptPreview()
}

@Preview
@Composable
private fun PreviewCandidatePreferencesAccountRu160() = PreferencesNarrow {
    PreferencesContent(PreferencesComponentPreview(longAddress)) {}
}

@Preview
@Composable
private fun PreviewCandidatePreferencesAccountEn160() = PreferencesNarrow {
    PreferencesContent(PreferencesComponentPreview(longAddress)) {}
}

@Preview
@Composable
private fun PreviewCandidatePreferencesRetryRu160() = PreferencesNarrow { DevicePreview(cacheFailure) }

@Preview
@Composable
private fun PreviewCandidatePreferencesRetryEn160() = PreferencesNarrow { DevicePreview(cacheFailure) }

@Preview
@Composable
private fun PreviewCandidatePreferencesClearedRu160() = PreferencesNarrow { DevicePreview(preferences.copy(cleared = true)) }

@Preview
@Composable
private fun PreviewCandidatePreferencesClearedEn160() = PreferencesNarrow { DevicePreview(preferences.copy(cleared = true)) }

@Preview
@Composable
private fun PreviewCandidatePreferencesConfirmRu160() = PreferencesNarrow {
    DevicePreview(cacheFailure)
    ClearPromptPreview()
}

@Preview
@Composable
private fun PreviewCandidatePreferencesConfirmEn160() = PreferencesNarrow {
    DevicePreview(cacheFailure)
    ClearPromptPreview()
}

@Composable
private fun CrashReportPreview() = MulberryTheme {
    Box(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)
            .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.32f)),
        contentAlignment = Alignment.Center,
    ) { CrashReportPrompt({}, {}) }
}

@Preview
@Composable
private fun PreviewCrashReportConsent() = ScreenPreview { CrashReportPreview() }

@Preview
@Composable
private fun PreviewCrashReportConsentRu160() = PreferencesNarrow { CrashReportPreview() }

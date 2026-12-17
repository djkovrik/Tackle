package com.sedsoftware.tackle.compose.preview

import androidx.compose.runtime.Composable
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

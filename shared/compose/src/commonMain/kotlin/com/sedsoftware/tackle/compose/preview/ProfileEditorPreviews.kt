package com.sedsoftware.tackle.compose.preview

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import com.sedsoftware.tackle.compose.ui.main.MainContent
import com.sedsoftware.tackle.domain.model.EditableProfile
import com.sedsoftware.tackle.domain.model.ProfileField
import com.sedsoftware.tackle.main.MainComponent
import com.sedsoftware.tackle.main.integration.MainComponentPreview
import com.sedsoftware.tackle.profile.ProfileEditorComponent.Model
import com.sedsoftware.tackle.profile.integration.ProfileTabComponentPreview
import org.jetbrains.compose.ui.tooling.preview.Preview

private val profile = EditableProfile(
    displayName = "Alex",
    note = "Cyclist and urban sketcher",
    fields = listOf(ProfileField("Portfolio", "https://example.org")),
    discoverable = true,
    avatar = "https://example.org/avatar.jpg",
    header = "https://example.org/header.jpg",
)
private val editor = Model(open = true, profile = profile, canDelete = true, supportsDiscovery = true)

@Composable
private fun EditorPreview(state: Model) = ScreenPreview {
    MainContent(MainComponentPreview(MainComponent.Child.ProfileTab(ProfileTabComponentPreview(editorState = state))))
}

@Preview
@Composable
private fun PreviewProfileEditor() = EditorPreview(editor)

@Preview
@Composable
private fun PreviewProfileEditorUnknown() = EditorPreview(
    editor.copy(profile = profile.copy(discoverable = null, avatar = "", header = ""), originalDiscovery = null, canDelete = false)
)

@Preview
@Composable
private fun PreviewProfileEditorLoadError() = EditorPreview(Model(open = true, failed = true))

@Preview
@Composable
private fun PreviewProfileEditorSaveError() = EditorPreview(editor.copy(dirty = true, failed = true))

@Preview
@Composable
private fun PreviewProfileEditorSaved() = EditorPreview(editor.copy(saved = true, maxFields = 1))

@Preview
@Composable
private fun PreviewProfileCollectionConsent() = EditorPreview(editor.copy(supportsCollections = true))

@Preview
@Composable
private fun PreviewProfileDiscovery() = ScreenPreview {
    MainContent(MainComponentPreview(MainComponent.Child.ProfileTab(ProfileTabComponentPreview(collectionsAvailable = true))))
}

private const val NARROW_WIDTH = 320
private const val LARGE_TEXT = 1.6f

@Composable
private fun NarrowEditor(state: Model) = ScreenPreview {
    BoxWithConstraints {
        CompositionLocalProvider(LocalDensity provides Density(constraints.maxWidth.toFloat() / NARROW_WIDTH, LARGE_TEXT)) {
            MainContent(MainComponentPreview(MainComponent.Child.ProfileTab(ProfileTabComponentPreview(editorState = state))))
        }
    }
}

@Preview
@Composable
private fun PreviewCandidateProfileEditorSaving() = EditorPreview(editor.copy(dirty = true, busy = true, saving = true))

@Preview
@Composable
private fun PreviewCandidateProfileEditorReading() = EditorPreview(editor.copy(busy = true, saving = true, refreshing = true))

@Preview
@Composable
private fun PreviewCandidateProfileEditorReloadRu160() = NarrowEditor(editor.copy(failed = true, refreshFailed = true))

@Preview
@Composable
private fun PreviewCandidateProfileEditorReloadEn160() = NarrowEditor(editor.copy(failed = true, refreshFailed = true))

@Preview
@Composable
private fun PreviewCandidateProfileEditorWriteRu160() = NarrowEditor(editor.copy(dirty = true, failed = true))

@Preview
@Composable
private fun PreviewCandidateProfileEditorWriteEn160() = NarrowEditor(editor.copy(dirty = true, failed = true))

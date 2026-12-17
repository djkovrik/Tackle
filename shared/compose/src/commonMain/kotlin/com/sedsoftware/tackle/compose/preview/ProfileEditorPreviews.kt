package com.sedsoftware.tackle.compose.preview

import androidx.compose.runtime.Composable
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
private val editor = Model(open = true, profile = profile, canDelete = true)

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
    editor.copy(profile = profile.copy(discoverable = null, avatar = "", header = ""), canDelete = false)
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

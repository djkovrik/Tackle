package com.sedsoftware.tackle.compose.preview

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.compose.ui.WindowClosePanel
import com.sedsoftware.tackle.compose.ui.WindowSavingMessage
import com.sedsoftware.tackle.root.WindowClose
import org.jetbrains.compose.ui.tooling.preview.Preview

@Preview
@Composable
private fun PreviewWindowCloseProfile() = CloseFormsPreview(setOf(WindowClose.Form.Profile))

@Preview
@Composable
private fun PreviewCandidateWindowCloseEditor() = CloseFormsPreview(setOf(WindowClose.Form.Editor))

@Preview
@Composable
private fun PreviewCandidateWindowCloseMultiple() = CloseFormsPreview(
    setOf(WindowClose.Form.Profile, WindowClose.Form.Follow, WindowClose.Form.Scheduled, WindowClose.Form.EditorWithAttachments)
)

@Preview
@Composable
private fun PreviewCandidateWindowCloseDirect() = CloseFormsPreview(setOf(WindowClose.Form.DirectWithAttachments))

@Composable
private fun CloseFormsPreview(forms: Set<WindowClose.Form>) = ScreenPreview {
    Box(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.32f)).padding(12.dp),
        contentAlignment = Alignment.Center,
    ) {
        WindowClosePanel(forms, stay = {}, discard = {})
    }
}

@Preview
@Composable
private fun PreviewWindowCloseSaving() = ScreenPreview { WindowSavingMessage() }

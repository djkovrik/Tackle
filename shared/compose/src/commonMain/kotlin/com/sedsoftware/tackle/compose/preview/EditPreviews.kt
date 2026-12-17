package com.sedsoftware.tackle.compose.preview

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.compose.ui.editor.EditContent
import com.sedsoftware.tackle.compose.ui.status.StatusMenuItem
import com.sedsoftware.tackle.compose.ui.status.StatusPreviewStubs
import com.sedsoftware.tackle.editor.EditComponent.Model
import com.sedsoftware.tackle.editor.integration.EditComponentPreview
import com.sedsoftware.tackle.main.model.StatusContextAction
import org.jetbrains.compose.ui.tooling.preview.Preview

private val editDraft = Model(
    text = "Yes! I cycled there this morning. The new bridge is open to pedestrians and bikes.",
    loading = false,
    canSave = true,
)

@Preview
@Composable
private fun PreviewEditMedia() = ScreenPreview {
    val image = StatusPreviewStubs.statusWithImageAttachments.mediaAttachments.first().copy(
        description = "The new cycle lane by the river",
    )
    EditContent(EditComponentPreview(editDraft.copy(sensitive = true, media = listOf(image))))
}

@Preview
@Composable
private fun PreviewEditPoll() = ScreenPreview {
    val poll = editDraft.copy(
        text = "Which route should we take on Sunday?",
        spoilerText = "Weekend plans",
        pollOptions = listOf("Riverside path", "Forest trail"),
    )
    EditContent(EditComponentPreview(poll))
}

@Preview
@Composable
private fun PreviewEditPollLocked() = ScreenPreview {
    val poll = editDraft.copy(
        text = "Which route should we take on Sunday?",
        pollOptions = listOf("Riverside path", "Forest trail"),
        pollLocked = true,
        canSave = false,
    )
    EditContent(EditComponentPreview(poll))
}

@Preview
@Composable
private fun PreviewEditLoading() = ScreenPreview {
    EditContent(EditComponentPreview(Model()))
}

@Preview
@Composable
private fun PreviewEditLoadError() = ScreenPreview {
    EditContent(EditComponentPreview(Model(loading = false, loadFailed = true)))
}

@Preview
@Composable
private fun PreviewEditSaveError() = ScreenPreview {
    EditContent(EditComponentPreview(editDraft.copy(saveFailed = true)))
}

@Preview
@Composable
private fun PreviewEditSaving() = ScreenPreview {
    EditContent(EditComponentPreview(editDraft.copy(saving = true, canSave = false)))
}

@Preview
@Composable
private fun PreviewAuthorMenu() = MenuPreview(
    listOf(StatusContextAction.QUOTE, StatusContextAction.QUOTES) + reactions +
        listOf(StatusContextAction.EDIT, StatusContextAction.DELETE, StatusContextAction.PIN) + readerActions,
)

@Preview
@Composable
private fun PreviewReaderMenu() = MenuPreview(
    listOf(StatusContextAction.REQUEST_QUOTE, StatusContextAction.QUOTES) + reactions + readerActions,
)

@Preview
@Composable
private fun PreviewTranslationMenu() = MenuPreview(listOf(StatusContextAction.TRANSLATE) + reactions + readerActions)

@Preview
@Composable
private fun PreviewReportPostMenu() = MenuPreview(reactions + readerActions + StatusContextAction.REPORT)

private val reactions = listOf(StatusContextAction.FAVOURITED_BY, StatusContextAction.REBLOGGED_BY)

private val readerActions = listOf(StatusContextAction.BOOKMARK, StatusContextAction.MUTE)

// Popups have their own window. Render the same menu items inside a Material surface.
@Composable
private fun MenuPreview(actions: List<StatusContextAction>) = ScreenPreview {
    Box(modifier = Modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.TopEnd) {
        Surface(shape = MaterialTheme.shapes.small, color = MaterialTheme.colorScheme.surfaceContainer, shadowElevation = 3.dp) {
            Column(modifier = Modifier.width(200.dp).padding(vertical = 8.dp)) {
                actions.forEach { action -> StatusMenuItem(action) {} }
            }
        }
    }
}

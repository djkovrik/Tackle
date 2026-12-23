package com.sedsoftware.tackle.compose.preview

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.compose.designsystem.control.MenuHandle
import com.sedsoftware.tackle.compose.designsystem.control.MenuPresentation
import com.sedsoftware.tackle.compose.designsystem.control.MenuRows
import com.sedsoftware.tackle.compose.designsystem.control.MenuWidth
import com.sedsoftware.tackle.compose.designsystem.theme.MulberryTheme
import com.sedsoftware.tackle.compose.designsystem.theme.TackleShapes
import com.sedsoftware.tackle.compose.ui.editor.EditContent
import com.sedsoftware.tackle.compose.ui.editor.EditDiscardDecision
import com.sedsoftware.tackle.compose.ui.status.DeletePrompt
import com.sedsoftware.tackle.compose.ui.status.StatusPreviewStubs
import com.sedsoftware.tackle.compose.ui.status.postCommands
import com.sedsoftware.tackle.editor.EditComponent.Model
import com.sedsoftware.tackle.editor.integration.EditComponentPreview
import com.sedsoftware.tackle.main.model.StatusContextAction
import com.sedsoftware.tackle.main.model.menuGroups
import org.jetbrains.compose.ui.tooling.preview.Preview

private val editDraft = Model(
    text = "Yes! I cycled there this morning. The new bridge is open to pedestrians and bikes.",
    loading = false,
    canSave = true,
    dirty = true,
    remaining = 418,
    limit = 500,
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
        remaining = 450,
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
        remaining = 463,
        dirty = false,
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
private fun PreviewCandidateEditText() = ScreenPreview {
    EditContent(EditComponentPreview(editDraft.copy(canSave = false, dirty = false)))
}

@Preview
@Composable
private fun PreviewCandidateEditLimit() = ScreenPreview {
    EditContent(EditComponentPreview(editDraft.copy(remaining = -1, limit = editDraft.text.length - 1, canSave = false)))
}

@Preview
@Composable
private fun PreviewCandidateEditUnavailable() = ScreenPreview {
    EditContent(EditComponentPreview(editDraft.copy(unavailable = true, canSave = false)))
}

@Preview
@Composable
private fun PreviewCandidateEditMediaRu160() = NarrowEdit(
    editDraft.copy(
        text = "На закате открыли новый мост.",
        media = StatusPreviewStubs.statusWithImageAttachments.mediaAttachments.take(2).mapIndexed { index, image ->
            image.copy(id = index.toString(), description = if (index == 0) "Вид с моста на реку" else "Велодорожка у набережной")
        },
        remaining = 471,
    ),
)

@Preview
@Composable
private fun PreviewCandidateEditPollEn160() = NarrowEdit(
    editDraft.copy(
        text = "Where should we ride?",
        spoilerText = "Weekend plans",
        pollOptions = listOf("The riverside path", "The old lighthouse"),
        remaining = 466,
    ),
)

@Preview
@Composable
private fun PreviewCandidateEditDiscardRu160() = NarrowEdit(
    editDraft.copy(text = "Мост открыли для пешеходов и велосипедистов.", remaining = 456),
    discard = true,
)

@Suppress("MagicNumber")
@Composable
private fun NarrowEdit(model: Model, discard: Boolean = false) = ScreenPreview {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        CompositionLocalProvider(LocalDensity provides Density(constraints.maxWidth.toFloat() / 320, 1.6f)) {
            EditContent(EditComponentPreview(model), initiallyExpanded = true)
            if (discard) MulberryTheme {
                Box(
                    Modifier.fillMaxSize().background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.32f)),
                    contentAlignment = Alignment.BottomCenter,
                ) {
                    EditDiscardDecision({}, {})
                }
            }
        }
    }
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

@Preview
@Composable
private fun PreviewPostDelete() = ScreenPreview {
    MulberryTheme {
        Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            DeletePrompt({}, {})
        }
    }
}

// Render the settled menu in the snapshot window.
@Composable
private fun MenuPreview(actions: List<StatusContextAction>) = ScreenPreview {
    val own = StatusContextAction.EDIT in actions
    val sheet = StatusContextAction.REPORT in actions || own
    val presentation = if (sheet) MenuPresentation.Sheet else MenuPresentation.Dropdown
    MulberryTheme {
        Box(Modifier.fillMaxSize().padding(8.dp), contentAlignment = if (sheet) Alignment.BottomCenter else Alignment.TopEnd) {
            Surface(
                shape = if (sheet) TackleShapes.sheet else TackleShapes.media,
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 3.dp,
            ) {
                Column(
                    Modifier.width(if (sheet) 320.dp else MenuWidth).padding(vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    if (sheet) MenuHandle()
                    MenuRows(
                        "Post actions", postCommands(actions.menuGroups(own)) {}, presentation, {}, {},
                        focusFirst = false, divideGroups = true,
                    )
                }
            }
        }
    }
}

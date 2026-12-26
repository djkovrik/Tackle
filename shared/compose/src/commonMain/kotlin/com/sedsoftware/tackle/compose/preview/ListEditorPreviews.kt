package com.sedsoftware.tackle.compose.preview

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.compose.designsystem.theme.MulberryTheme
import com.sedsoftware.tackle.compose.ui.lists.ListEditor
import com.sedsoftware.tackle.compose.ui.lists.ListEditorDecision
import com.sedsoftware.tackle.domain.model.MastodonList
import com.sedsoftware.tackle.domain.model.params.ParamsList
import com.sedsoftware.tackle.domain.model.type.ListRepliesPolicy
import com.sedsoftware.tackle.root.ListsComponent.Editor
import com.sedsoftware.tackle.root.ListsComponent.Model
import com.sedsoftware.tackle.root.integration.ListsComponentPreview
import org.jetbrains.compose.ui.tooling.preview.Preview

private val initial = ParamsList("Weekend rides", ListRepliesPolicy.FOLLOWED, true)
private val original = MastodonList("32", initial.title, initial.repliesPolicy, initial.exclusive)
private val edited = Editor(original, initial, ParamsList("Sunday rides", ListRepliesPolicy.NONE, false))
private val create = Editor(null, ParamsList("", ListRepliesPolicy.LIST, false))
private val form = Model(loading = false, editor = edited)
private const val EDITOR_WIDTH = 320
private const val EDITOR_FONT = 1.6f

@Composable
private fun EditorPreview(model: Model, expanded: Boolean = false) = SheetPreview {
    MulberryTheme {
        ListEditor(ListsComponentPreview(model), model, checkNotNull(model.editor), expanded, interactive = false)
    }
}

@Preview
@Composable
private fun PreviewCandidateListEditorNew() = EditorPreview(form.copy(editor = create))

@Preview
@Composable
private fun PreviewCandidateListEditorReplies() = EditorPreview(form, expanded = true)

@Preview
@Composable
private fun PreviewCandidateListEditorTitleOnly() = EditorPreview(
    form.copy(editor = Editor(original.copy(repliesPolicy = null, exclusive = null), ParamsList(initial.title)))
)

@Preview
@Composable
private fun PreviewCandidateListEditorBlank() = EditorPreview(form.copy(editor = edited.copy(draft = initial.copy(title = "  "))))

@Preview
@Composable
private fun PreviewCandidateListEditorSaving() = EditorPreview(form.copy(busy = true))

@Preview
@Composable
private fun PreviewCandidateListEditorError() = EditorPreview(form.copy(changeFailed = true))

@Preview
@Composable
private fun PreviewCandidateListEditorCheck() = EditorPreview(form.copy(changeFailed = true, uncertain = true))

@Composable
private fun NarrowEditor(title: String, keyboard: Boolean) {
    val editor = edited.copy(draft = edited.draft.copy(title = title))
    val model = form.copy(editor = editor)
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val density = Density(constraints.maxWidth.toFloat() / EDITOR_WIDTH, EDITOR_FONT)
        CompositionLocalProvider(LocalDensity provides density) {
            SheetPreview {
                MulberryTheme {
                    Box(if (keyboard) Modifier.heightIn(max = 388.dp) else Modifier) {
                        ListEditor(ListsComponentPreview(model), model, editor, showOptions = !keyboard, interactive = false)
                    }
                }
            }
        }
    }
}

@Preview
@Composable
private fun PreviewCandidateListEditorEn160() = NarrowEditor("Weekend rides along canals and historical streets", false)

@Preview
@Composable
private fun PreviewCandidateListEditorRu160() = NarrowEditor("Велопрогулки по набережным и паркам Санкт-Петербурга", false)

@Preview
@Composable
private fun PreviewCandidateListEditorKeyboardEn160() = NarrowEditor("Weekend rides", true)

@Preview
@Composable
private fun PreviewCandidateListEditorKeyboardRu160() = NarrowEditor("Велопрогулки", true)

@Composable
private fun EditorDialogPreview(decision: Editor? = null) = ScreenPreview {
    MulberryTheme {
        Box(
            Modifier.fillMaxSize().background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.32f)),
            contentAlignment = Alignment.Center,
        ) {
            if (decision != null) {
                ListEditorDecision(decision, {}, interactive = false) {}
            } else {
                Surface(Modifier.widthIn(max = 420.dp), shape = MaterialTheme.shapes.extraLarge) {
                    ListEditor(ListsComponentPreview(form), form, edited, interactive = false)
                }
            }
        }
    }
}

@Preview
@Composable
private fun PreviewCandidateListEditorDialog() = EditorDialogPreview()

@Preview
@Composable
private fun PreviewCandidateListEditorDelete() = EditorDialogPreview(edited.copy(deleting = true))

@Preview
@Composable
private fun PreviewCandidateListEditorDiscard() = EditorDialogPreview(edited.copy(discard = true))

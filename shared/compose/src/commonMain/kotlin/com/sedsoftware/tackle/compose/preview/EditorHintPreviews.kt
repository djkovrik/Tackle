package com.sedsoftware.tackle.compose.preview

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.compose.designsystem.control.MenuPresentation
import com.sedsoftware.tackle.compose.designsystem.theme.MulberryTheme
import com.sedsoftware.tackle.compose.ui.CompositionLocalProviders.LocalPostMenuPresentation
import com.sedsoftware.tackle.compose.ui.editor.EditorContent
import com.sedsoftware.tackle.compose.ui.editor.content.DesktopHintMenu
import com.sedsoftware.tackle.domain.model.AppLocale
import com.sedsoftware.tackle.domain.model.CustomEmoji
import com.sedsoftware.tackle.editor.integration.EditorComponentPreview
import com.sedsoftware.tackle.editor.model.EditorInputHintItem
import org.jetbrains.compose.ui.tooling.preview.Preview

private val accounts = listOf(
    EditorInputHintItem.Account("", "mira", "mira@photographers.community.mountains.example"),
    EditorInputHintItem.Account("", "mira", "mira@photo.example"),
    EditorInputHintItem.Account("", "mila", "mila@social.example"),
    EditorInputHintItem.Account("", "mike", "mike@hike.example"),
)

private const val NARROW_WIDTH = 320f
private const val LARGE_FONT = 1.6f

@Preview
@Composable
private fun PreviewCandidateEditorHintsRu160() = HintPreview("Идём в горы с @mi", accounts, true)

@Preview
@Composable
private fun PreviewCandidateEditorHintsEn160() = HintPreview(
    "Already at the summit :mo",
    listOf("mountain", "moon", "morning", "mountain_bike").map { EditorInputHintItem.Emoji(it, "") },
    false,
)

@Preview
@Composable
private fun PreviewCandidateEditorHintsDesktop() = ScreenPreview {
    // Native popup placement is exercised by the Desktop route. Render its production menu body here.
    MulberryTheme {
        DesktopHintMenu(accounts, 1, "social.example", {}, Modifier.padding(16.dp).width(320.dp).heightIn(max = 146.dp))
    }
}

@Composable
private fun HintPreview(body: String, items: List<EditorInputHintItem>, ru: Boolean) = ScreenPreview {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        CompositionLocalProvider(
            LocalDensity provides Density(constraints.maxWidth.toFloat() / NARROW_WIDTH, LARGE_FONT),
            LocalPostMenuPresentation provides MenuPresentation.Sheet,
        ) {
            EditorContent(
                EditorComponentPreview(
                    nickname = "alex",
                    domain = "social.example",
                    selectedLocale = if (ru) AppLocale("Русский", "ru") else AppLocale("English", "en"),
                    statusText = body,
                    statusCharactersLeft = 500 - body.length,
                    emojisButtonAvailable = true,
                    suggestions = items,
                ),
                modifier = Modifier.height(416.dp),
            )
        }
    }
}

@Preview
@Composable
private fun PreviewCandidateEditorEmojiLimit() = ScreenPreview {
    val body = "Already at the summit"
    EditorContent(
        EditorComponentPreview(
            nickname = "alex",
            domain = "social.example",
            selectedLocale = AppLocale("English", "en"),
            statusText = body,
            statusCharactersLimit = body.length + 1,
            statusCharactersLeft = 1,
            insertionOverflow = 5,
            emojisContentVisible = true,
            emojisButtonAvailable = true,
            emojis = listOf(CustomEmoji("moon", "", "", true, "Sky")),
        )
    )
}

package com.sedsoftware.tackle.compose.preview

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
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
import com.sedsoftware.tackle.compose.designsystem.theme.MulberryTheme
import com.sedsoftware.tackle.compose.designsystem.theme.TackleShapes
import com.sedsoftware.tackle.compose.ui.editor.EditorContent
import com.sedsoftware.tackle.compose.ui.editor.child.header.content.LanguageSheet
import com.sedsoftware.tackle.compose.ui.editor.child.header.content.RecentLanguages
import com.sedsoftware.tackle.domain.model.AppLocale
import com.sedsoftware.tackle.editor.integration.EditorComponentPreview
import org.jetbrains.compose.ui.tooling.preview.Preview

@Preview
@Composable
private fun PreviewCandidateEditorLanguageRecentRu160() = LanguagePreview(true, null)

@Preview
@Composable
private fun PreviewCandidateEditorLanguageListEn160() = LanguagePreview(false, "")

@Preview
@Composable
private fun PreviewCandidateEditorLanguageSearchRu160() = LanguagePreview(true, "нем")

@Preview
@Composable
private fun PreviewCandidateEditorLanguageEmptyEn160() = LanguagePreview(false, "zzz")

private const val LANGUAGE_WIDTH = 320f
private const val LANGUAGE_SCALE = 1.6f
private const val LANGUAGE_SCRIM = 0.32f

@Composable
private fun LanguagePreview(ru: Boolean, query: String?) = ScreenPreview {
    val languages = listOf(
        AppLocale(if (ru) "Шотландский гэльский" else "Scottish Gaelic", "gd"),
        AppLocale(if (ru) "Русский" else "Russian", "ru"),
        AppLocale("ZZ", "zz"),
        AppLocale(if (ru) "Немецкий" else "German", "de"),
        AppLocale(if (ru) "Английский" else "English", "en"),
    )
    val editor = EditorComponentPreview(
        nickname = "mira", domain = "social.example", selectedLocale = languages.first(), localePickerAvailable = true,
    )
    val model = editor.header.model.value.copy(
        recommendedLocale = languages.last(), availableLocales = languages, recentLocales = languages.dropLast(2),
    )
    BoxWithConstraints(Modifier.fillMaxSize()) {
        CompositionLocalProvider(LocalDensity provides Density(constraints.maxWidth.toFloat() / LANGUAGE_WIDTH, LANGUAGE_SCALE)) {
            EditorContent(editor)
            MulberryTheme {
                // Paparazzi captures the host, so render the same popup and dialog bodies inline.
                Box(
                    Modifier.fillMaxSize().background(MaterialTheme.colorScheme.scrim.copy(alpha = LANGUAGE_SCRIM)),
                    contentAlignment = if (query == null) Alignment.Center else Alignment.BottomCenter,
                ) {
                    if (query == null) {
                        Surface(Modifier.width(280.dp), shape = TackleShapes.media) { RecentLanguages(model) }
                    } else {
                        LanguageSheet(model, query)
                    }
                }
            }
        }
    }
}

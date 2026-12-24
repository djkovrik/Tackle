package com.sedsoftware.tackle.compose.ui.editor.child.header.content

import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.sedsoftware.tackle.compose.designsystem.control.MulberrySearchField
import com.sedsoftware.tackle.compose.designsystem.control.sheetMaxWidth
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasGlyph
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasIcon
import com.sedsoftware.tackle.compose.designsystem.theme.TackleShapes
import com.sedsoftware.tackle.compose.designsystem.theme.TackleSpacing
import com.sedsoftware.tackle.compose.designsystem.theme.tackleActionSize
import com.sedsoftware.tackle.domain.model.AppLocale
import com.sedsoftware.tackle.editor.header.EditorHeaderComponent
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.common_cancel
import tackle.shared.compose.generated.resources.editor_language_all
import tackle.shared.compose.generated.resources.editor_language_empty
import tackle.shared.compose.generated.resources.editor_language_recent
import tackle.shared.compose.generated.resources.editor_language_search
import tackle.shared.compose.generated.resources.editor_language_title

private const val SHEET_HEIGHT = 0.84f

@Composable
internal fun LanguageSelectorDialog(component: EditorHeaderComponent, model: EditorHeaderComponent.Model) {
    var searching by remember { mutableStateOf(false) }
    var returning by remember { mutableStateOf(false) }
    var active by remember(searching) { mutableStateOf(true) }
    DisposableEffect(searching) { onDispose { active = false } }
    fun current() = active && component.model.value.localePickerDisplayed
    val close = { if (current()) component.onLocalePickerRequest(false) }
    val select: (AppLocale) -> Unit = { if (current()) component.onLocaleSelect(it) }
    if (searching) {
        val back = {
            if (current()) {
                returning = true
                searching = false
            }
        }
        Dialog(onDismissRequest = back, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Box(Modifier.fillMaxSize().systemBarsPadding().imePadding(), contentAlignment = Alignment.BottomCenter) {
                Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { close() } })
                LanguageSheet(model, back = back, close = close, select = select)
            }
        }
    } else {
        DropdownMenu(
            expanded = true, onDismissRequest = close, modifier = Modifier.width(280.dp),
            shape = TackleShapes.media, containerColor = MaterialTheme.colorScheme.surface,
        ) {
            RecentLanguages(model, returning, close, { if (current()) searching = true }, select)
        }
    }
}

private fun Modifier.languagePane(title: String, back: () -> Unit) =
    semantics { paneTitle = title }.onPreviewKeyEvent {
        if (it.key == Key.Escape || it.key == Key.Back) {
            if (it.type == KeyEventType.KeyUp) back()
            true
        } else false
    }

@Composable
internal fun RecentLanguages(
    model: EditorHeaderComponent.Model,
    returning: Boolean = false,
    close: () -> Unit = {},
    showAll: () -> Unit = {},
    select: (AppLocale) -> Unit = {},
) {
    val title = stringResource(Res.string.editor_language_recent)
    val focus = remember { FocusRequester() }
    Column(Modifier.fillMaxWidth().languagePane(title, close)) {
        LanguageTitle(title, close, focus.takeUnless { returning })
        Column(Modifier.selectableGroup()) {
            model.recentLocales.forEach { LanguageOption(it, model, false, select) }
        }
        HorizontalDivider()
        Row(
            Modifier.fillMaxWidth().then(if (returning) Modifier.focusRequester(focus) else Modifier)
                .testTag("editor:languages").clickable(role = Role.Button, onClick = showAll)
                .tackleActionSize().padding(horizontal = TackleSpacing.quoteInset),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(stringResource(Res.string.editor_language_all), Modifier.weight(1f), color = MaterialTheme.colorScheme.primary)
            AtlasGlyph(AtlasIcon.MATERIAL_EXPAND_MORE, tint = MaterialTheme.colorScheme.primary)
        }
    }
    LaunchedEffect(Unit) { focus.requestFocus() }
}

@Composable
internal fun LanguageSheet(
    model: EditorHeaderComponent.Model,
    initialQuery: String = "",
    back: () -> Unit = {},
    close: () -> Unit = {},
    select: (AppLocale) -> Unit = {},
) {
    val title = stringResource(Res.string.editor_language_title)
    val focus = remember { FocusRequester() }
    var query by remember { mutableStateOf(initialQuery) }
    val options = remember(model) {
        val priority = listOf(model.selectedLocale, model.recommendedLocale)
        (priority + model.availableLocales.sortedBy { it.languageName.lowercase() } + model.recentLocales)
            .filter { it.languageCode.isNotBlank() }.distinctBy { it.languageCode.lowercase() }
    }
    val term = query.trim()
    val matches = options.filter {
        it.languageName.contains(term, ignoreCase = true) || it.languageCode.contains(term, ignoreCase = true)
    }
    val priority = matches.takeWhile {
        it.languageCode.equals(model.selectedLocale.languageCode, ignoreCase = true) ||
            it.languageCode.equals(model.recommendedLocale.languageCode, ignoreCase = true)
    }.size
    Surface(
        Modifier.widthIn(max = sheetMaxWidth(desktopMax = 560.dp)).fillMaxWidth().fillMaxHeight(SHEET_HEIGHT).languagePane(title, back),
        shape = TackleShapes.sheet,
    ) {
        Column {
            LanguageTitle(title, close)
            MulberrySearchField(
                query, { query = it }, stringResource(Res.string.editor_language_search),
                Modifier.padding(horizontal = TackleSpacing.quoteInset).focusRequester(focus).testTag("editor:languageSearch"),
            )
            val displayedQuery = query
            key(displayedQuery) {
                var valid by remember { mutableStateOf(true) }
                DisposableEffect(Unit) { onDispose { valid = false } }
                LazyColumn(Modifier.fillMaxWidth().weight(1f, fill = false).selectableGroup()) {
                    if (matches.isEmpty()) item {
                        Text(
                            stringResource(Res.string.editor_language_empty),
                            Modifier.padding(TackleSpacing.screenEdge).semantics { liveRegion = LiveRegionMode.Polite },
                        )
                    }
                    itemsIndexed(matches, key = { _, item -> item.languageCode }) { index, item ->
                        if (index > 0 && index == priority) HorizontalDivider()
                        LanguageOption(item, model, true) {
                            if (valid && query == displayedQuery) select(it)
                        }
                    }
                }
            }
        }
    }
    LaunchedEffect(Unit) { focus.requestFocus() }
}

@Composable
private fun LanguageTitle(title: String, close: () -> Unit, cancelFocus: FocusRequester? = null) {
    val cancel = stringResource(Res.string.common_cancel)
    Row(Modifier.padding(start = TackleSpacing.quoteInset), verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
        Box(
            (cancelFocus?.let { Modifier.focusRequester(it) } ?: Modifier)
                .semantics { contentDescription = cancel }.clickable(role = Role.Button, onClick = close).tackleActionSize(),
            contentAlignment = Alignment.Center,
        ) {
            AtlasGlyph(AtlasIcon.ATTACHMENT_CANCEL, tint = MaterialTheme.colorScheme.onSurface)
        }
    }
}

@Composable
private fun LanguageOption(
    locale: AppLocale,
    model: EditorHeaderComponent.Model,
    showRecommendation: Boolean,
    select: (AppLocale) -> Unit,
) {
    LanguageSelectorItem(
        checked = locale.languageCode.equals(model.selectedLocale.languageCode, ignoreCase = true),
        default = showRecommendation && locale.languageCode.equals(model.recommendedLocale.languageCode, ignoreCase = true),
        language = locale.languageName, code = locale.languageCode, onClick = { select(locale) },
    )
}

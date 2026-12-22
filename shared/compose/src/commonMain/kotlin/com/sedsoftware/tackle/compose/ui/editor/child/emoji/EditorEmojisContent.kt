package com.sedsoftware.tackle.compose.ui.editor.child.emoji

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.github.panpf.sketch.rememberAsyncImagePainter
import com.sedsoftware.tackle.compose.designsystem.control.MulberrySearchField
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasGlyph
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasIcon
import com.sedsoftware.tackle.compose.designsystem.theme.tackleActionSize
import com.sedsoftware.tackle.compose.theme.TackleScreenPreview
import com.sedsoftware.tackle.compose.ui.editor.child.emoji.content.EditorEmoji
import com.sedsoftware.tackle.domain.model.CustomEmoji
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.ui.tooling.preview.Preview
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.editor_emoji_close_search
import tackle.shared.compose.generated.resources.editor_emoji_empty
import tackle.shared.compose.generated.resources.editor_emoji_keyboard
import tackle.shared.compose.generated.resources.editor_emoji_no_results
import tackle.shared.compose.generated.resources.editor_emoji_search
import tackle.shared.compose.generated.resources.editor_keyboard
import tackle.shared.compose.generated.resources.editor_no_category
import tackle.shared.compose.generated.resources.emoji_sample
import tackle.shared.compose.generated.resources.emoji_sample2

@Composable
internal fun EditorEmojisContent(
    emojis: Map<String, List<CustomEmoji>>,
    modifier: Modifier = Modifier,
    onClick: (CustomEmoji) -> Unit = {},
    painter: @Composable (String) -> Painter = {
        if (LocalInspectionMode.current) painterResource(Res.drawable.emoji_sample) else rememberAsyncImagePainter(it)
    },
    category: String? = null,
    onCategory: (String) -> Unit = {},
    query: String? = null,
    onQuery: (String?) -> Unit = {},
    onKeyboard: () -> Unit = {},
    autoFocus: Boolean = false,
) {
    val keyboard = LocalSoftwareKeyboardController.current
    val categories = remember(emojis) { emojis.filterValues { it.isNotEmpty() }.keys.toList() }
    val selected = category?.takeIf { it in categories } ?: categories.firstOrNull()
    val results = remember(emojis, selected, query) {
        if (query == null) {
            emojis.filterKeys { it == selected }
        } else {
            val code = query.trim().replace(":", "")
            emojis.mapValues { (_, group) -> group.filter { it.shortcode.contains(code, ignoreCase = true) } }
                .filterValues { it.isNotEmpty() }
        }
    }
    Column(modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface).testTag("editor:emoji:panel")) {
        HorizontalDivider()
        Row(Modifier.padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            val searchButton = remember { FocusRequester() }
            if (autoFocus && query == null) LaunchedEffect(searchButton) { searchButton.requestFocus() }
            val description = stringResource(if (query == null) Res.string.editor_emoji_search else Res.string.editor_emoji_close_search)
            IconButton(
                onClick = {
                    if (query != null) keyboard?.hide()
                    onQuery(if (query == null) "" else null)
                },
                modifier = Modifier.focusRequester(searchButton).tackleActionSize().testTag("editor:emoji:search")
                    .semantics { contentDescription = description },
            ) {
                AtlasGlyph(
                    if (query == null) AtlasIcon.MATERIAL_SEARCH else AtlasIcon.EDITOR_BACK,
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
            if (query == null) {
                EmojiCategories(categories, selected, onCategory, Modifier.weight(1f))
            } else {
                val focus = remember { FocusRequester() }
                MulberrySearchField(
                    value = query,
                    onValueChange = onQuery,
                    keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
                    label = stringResource(Res.string.editor_emoji_search),
                    modifier = Modifier.weight(1f).focusRequester(focus).testTag("editor:emoji:query"),
                )
                if (autoFocus) LaunchedEffect(focus) { focus.requestFocus() }
            }
            IconButton(onClick = onKeyboard, modifier = Modifier.tackleActionSize().testTag("editor:emoji:keyboard")) {
                Icon(
                    painterResource(Res.drawable.editor_keyboard),
                    stringResource(Res.string.editor_emoji_keyboard),
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
        }
        key(query, selected) {
            EmojiGrid(results, query != null, categories.isEmpty(), painter, onClick)
        }
    }
}

@Composable
private fun EmojiCategories(categories: List<String>, selected: String?, onCategory: (String) -> Unit, modifier: Modifier = Modifier) {
    val index = categories.indexOf(selected).coerceAtLeast(0)
    val state = rememberLazyListState(initialFirstVisibleItemIndex = index)
    if (selected != null) LaunchedEffect(index) { state.scrollToItem(index) }
    LazyRow(modifier.selectableGroup(), state = state) {
        items(categories, key = { it }) { name ->
            val active = name == selected
            val accent = MaterialTheme.colorScheme.primary
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.testTag("editor:emoji:category:$name")
                    .selectable(active, role = Role.Tab, onClick = { onCategory(name) })
                    .tackleActionSize().drawBehind {
                        if (active) {
                            val line = 3.dp.toPx()
                            val y = size.height - line / 2
                            drawLine(accent, Offset(0f, y), Offset(size.width, y), line)
                        }
                    }.padding(horizontal = 10.dp),
            ) {
                Text(
                    name.ifBlank { stringResource(Res.string.editor_no_category) },
                    color = if (active) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun EmojiGrid(
    results: Map<String, List<CustomEmoji>>,
    searching: Boolean,
    emptyServer: Boolean,
    painter: @Composable (String) -> Painter,
    onClick: (CustomEmoji) -> Unit,
) {
    LazyVerticalGrid(columns = GridCells.FixedSize(48.dp), contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)) {
        if (results.isEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Text(
                    stringResource(if (emptyServer) Res.string.editor_emoji_empty else Res.string.editor_emoji_no_results),
                    modifier = Modifier.padding(8.dp).semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
        }
        results.forEach { (name, group) ->
            if (searching) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Text(
                        name.ifBlank { stringResource(Res.string.editor_no_category) },
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.padding(8.dp).semantics { heading() },
                    )
                }
            }
            items(group) { emoji ->
                EditorEmoji(
                    painter = painter(emoji.staticUrl.ifBlank { emoji.url }),
                    shortcode = emoji.shortcode,
                    modifier = Modifier.size(48.dp).testTag("editor:emoji:${emoji.shortcode}"),
                    onClick = { onClick(emoji) },
                )
            }
        }
    }
}

@Preview
@Composable
private fun EditorEmojisContentPreview() {
    val emojis = List(20) { CustomEmoji("shortcode_$it", "$it", "", true, "Greetings") }
    TackleScreenPreview {
        EditorEmojisContent(
            emojis = emojis.groupBy { it.category },
            modifier = Modifier.height(224.dp),
            painter = { painterResource(if (it.toInt() % 2 == 0) Res.drawable.emoji_sample else Res.drawable.emoji_sample2) },
        )
    }
}

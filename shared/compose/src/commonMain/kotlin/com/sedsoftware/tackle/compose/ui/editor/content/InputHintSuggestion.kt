package com.sedsoftware.tackle.compose.ui.editor.content

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick as semanticClick
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.compose.designsystem.control.MenuPresentation
import com.sedsoftware.tackle.compose.designsystem.theme.TackleShapes
import com.sedsoftware.tackle.compose.designsystem.theme.TackleSpacing
import com.sedsoftware.tackle.compose.designsystem.theme.tackleActionSize
import com.sedsoftware.tackle.compose.ui.CompositionLocalProviders.LocalPostMenuPresentation
import com.sedsoftware.tackle.compose.widget.TackleImage
import com.sedsoftware.tackle.editor.model.EditorInputHintItem

private const val HINT_HEIGHT_FRACTION = 0.55f

@Composable
internal fun MobileInputHints(
    suggestions: List<EditorInputHintItem>,
    onSelect: (EditorInputHintItem) -> Unit,
    modifier: Modifier = Modifier,
    domain: String = "",
) {
    if (suggestions.isEmpty() || LocalPostMenuPresentation.current != MenuPresentation.Sheet) return
    key(suggestions) {
        BoxWithConstraints(modifier.fillMaxWidth().testTag("editor:hints")) {
            val height = minOf(180.dp, maxHeight * HINT_HEIGHT_FRACTION)
            if (suggestions.first() is EditorInputHintItem.Account) {
                Column {
                    HorizontalDivider()
                    LazyColumn(Modifier.heightIn(max = height)) {
                        itemsIndexed(suggestions) { index, item ->
                            HintRow(item, domain, index, onSelect, accountList = true)
                        }
                    }
                }
            } else {
                val available = (maxWidth - 24.dp).coerceAtLeast(TackleSpacing.minimumTarget)
                LazyRow(
                    modifier = Modifier.heightIn(max = height),
                    contentPadding = PaddingValues(horizontal = TackleSpacing.quoteInset, vertical = TackleSpacing.step),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    itemsIndexed(suggestions) { index, item ->
                        HintRow(item, domain, index, onSelect, modifier = Modifier.widthIn(max = available))
                    }
                }
            }
        }
    }
}

@Composable
internal fun DesktopHintMenu(
    items: List<EditorInputHintItem>,
    active: Int,
    domain: String,
    onSelect: (EditorInputHintItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = modifier.testTag("editor:hints"),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, colors.outlineVariant),
        shadowElevation = TackleSpacing.step,
    ) {
        val list = rememberLazyListState()
        LaunchedEffect(active, items) {
            val layout = list.layoutInfo
            val item = layout.visibleItemsInfo.find { it.index == active }
            if (item == null || item.offset < layout.viewportStartOffset || item.offset + item.size > layout.viewportEndOffset) {
                list.scrollToItem(active)
            }
        }
        LazyColumn(state = list) {
            itemsIndexed(items) { index, item ->
                HintRow(item, domain, index, onSelect, highlighted = index == active)
            }
        }
    }
}

@Composable
private fun HintRow(
    item: EditorInputHintItem,
    domain: String,
    index: Int,
    onSelect: (EditorInputHintItem) -> Unit,
    modifier: Modifier = Modifier,
    accountList: Boolean = false,
    highlighted: Boolean? = null,
) {
    val colors = MaterialTheme.colorScheme
    val chip = !accountList && highlighted == null
    val background = when {
        chip -> colors.surfaceVariant
        highlighted == true -> colors.primaryContainer
        else -> Color.Transparent
    }
    val shape = if (chip) Modifier.clip(RoundedCornerShape(24.dp)) else Modifier.fillMaxWidth()
    Row(
        modifier = modifier.then(shape).background(background)
            .testTag("editor:hint:$index")
            .focusProperties { canFocus = false }
            .semantics {
                if (highlighted != null) selected = highlighted
                // Keep a retained accessibility action bound to the result it described.
                semanticClick {
                    onSelect(item)
                    true
                }
            }
            .clickable(role = Role.Button) { onSelect(item) }
            .tackleActionSize()
            .heightIn(min = if (accountList) 60.dp else TackleSpacing.minimumTarget)
            .padding(horizontal = if (accountList) TackleSpacing.screenEdge else TackleSpacing.quoteInset, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (chip) 6.dp else 10.dp),
    ) {
        val style = MaterialTheme.typography.bodyMedium
        val color = if (highlighted == true) colors.onPrimaryContainer else colors.onSurface
        when (item) {
            is EditorInputHintItem.Account -> {
                TackleImage(
                    item.avatar, null, null,
                    modifier = Modifier.size(if (accountList) 34.dp else 26.dp).clip(TackleShapes.avatar),
                    contentScale = ContentScale.Crop,
                )
                val address = item.acct.ifBlank { item.username }.removePrefix("@")
                val user = "@" + address.substringBefore('@')
                val server = address.substringAfter('@', domain).takeIf { it.isNotBlank() }?.let { "@$it" }.orEmpty()
                if (accountList) {
                    Column {
                        Text(user, style = style, fontWeight = FontWeight.SemiBold, color = color)
                        if (server.isNotEmpty()) Text(server, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                    }
                } else {
                    Text(user + server, style = style, color = color)
                }
            }
            is EditorInputHintItem.Emoji -> {
                TackleImage(item.url, null, null, modifier = Modifier.size(26.dp))
                Text(":${item.shortcode}:", style = style, color = color)
            }
            is EditorInputHintItem.HashTag -> Text("#${item.text}", style = style, color = color)
        }
    }
}

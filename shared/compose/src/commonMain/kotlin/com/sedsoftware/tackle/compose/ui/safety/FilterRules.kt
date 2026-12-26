package com.sedsoftware.tackle.compose.ui.safety

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasGlyph
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasIcon
import com.sedsoftware.tackle.compose.designsystem.theme.TackleSpacing
import com.sedsoftware.tackle.compose.designsystem.theme.tackleActionSize
import com.sedsoftware.tackle.compose.ui.reactions.PreserveRowOffset
import com.sedsoftware.tackle.domain.model.Filter
import com.sedsoftware.tackle.profile.safety.FiltersComponent.Draft
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.common_delete
import tackle.shared.compose.generated.resources.filters_add_keyword
import tackle.shared.compose.generated.resources.filters_add_post
import tackle.shared.compose.generated.resources.filters_no_posts
import tackle.shared.compose.generated.resources.filters_no_words
import tackle.shared.compose.generated.resources.filters_none
import tackle.shared.compose.generated.resources.filters_posts
import tackle.shared.compose.generated.resources.filters_remove_post
import tackle.shared.compose.generated.resources.filters_remove_rule
import tackle.shared.compose.generated.resources.filters_remove_word
import tackle.shared.compose.generated.resources.filters_whole
import tackle.shared.compose.generated.resources.filters_words

// Scoped to an open filter, including editor round trips and removal of the final rule.
internal class FilterRules(filter: Filter?) {
    var posts by mutableStateOf(filter != null && filter.keywords.isEmpty() && filter.statuses.isNotEmpty())
    private val wordsList = LazyListState()
    private val postsList = LazyListState()
    val list get() = if (posts) postsList else wordsList
    private var editAnchor: Pair<Int, Int>? = null

    fun rememberAnchor() {
        editAnchor = list.firstVisibleItemIndex to list.firstVisibleItemScrollOffset
    }

    suspend fun finishEdit(saved: Boolean) {
        val anchor = editAnchor
        editAnchor = null
        if (!saved && anchor != null) list.scrollToItem(anchor.first, anchor.second)
    }
}

private const val ADD_INDEX = 2
private const val FIRST_RULE_INDEX = ADD_INDEX + 1

private fun Filter.returnIndex(posts: Boolean, id: String?): Int {
    val index = if (posts) statuses.indexOfFirst { it.id == id } else keywords.indexOfFirst { it.id == id }
    return if (index < 0) ADD_INDEX else index + FIRST_RULE_INDEX
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun Rules(filter: Filter, actions: FilterActions, state: FilterRules) {
    val posts = state.posts
    val draft = actions.model.draft
    val enabled = !actions.model.busy && draft == null
    var origin by remember(state) { mutableStateOf<Draft?>(null) }
    if (draft != null && origin == null) SideEffect { origin = draft }
    val returning = origin?.takeIf { enabled }
    val target = returning?.let { filter.returnIndex(posts, actions.model.savedRuleId ?: (it as? Draft.Keyword)?.id) }
    if (target != null) LaunchedEffect(returning, target) {
        withFrameNanos { }
        if (state.list.layoutInfo.visibleItemsInfo.none { it.index == target }) state.list.scrollToItem(target)
    }

    // Request only after the lazy row is mounted, even if the window resized under the dialog.
    @Composable
    fun returnFocus(index: Int): Modifier {
        if (target != index) return Modifier
        val focus = remember { FocusRequester() }
        LaunchedEffect(returning, index) {
            withFrameNanos { }
            withFrameNanos { }
            focus.requestFocus()
            withFrameNanos { }
            state.finishEdit(actions.model.savedRuleId != null)
            origin = null
        }
        return Modifier.focusRequester(focus)
    }
    val emptyTab = if (posts) filter.statuses.isEmpty() else filter.keywords.isEmpty()
    val restoring = returning != null && actions.model.savedRuleId == null
    val spec = if (restoring) PreserveRowOffset else LocalBringIntoViewSpec.current
    CompositionLocalProvider(LocalBringIntoViewSpec provides spec) {
        LazyColumn(Modifier.fillMaxSize().testTag("filters.rules"), state.list) {
            item {
                Column(Modifier.padding(TackleSpacing.screenEdge), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(stringResource(filter.filterAction.label()), style = MaterialTheme.typography.titleMedium)
                    Text(filter.context.map { stringResource(it.label()) }.joinToString(), style = MaterialTheme.typography.bodyMedium)
                    Text(filterExpiry(filter), style = MaterialTheme.typography.bodySmall)
                }
            }
            item {
                Row(Modifier.fillMaxWidth().selectableGroup(), verticalAlignment = Alignment.Bottom) {
                    RuleTab(stringResource(Res.string.filters_words, filter.keywords.size), !posts, enabled, Modifier.weight(1f)) {
                        actions.perform { state.posts = false }
                    }
                    RuleTab(stringResource(Res.string.filters_posts, filter.statuses.size), posts, enabled, Modifier.weight(1f)) {
                        actions.perform { state.posts = true }
                    }
                }
            }
            item(key = if (posts) "add-post" else "add-keyword") {
                val label = if (posts) Res.string.filters_add_post else Res.string.filters_add_keyword
                AddFilterRow(stringResource(label), enabled, returnFocus(ADD_INDEX).testTag("filter-add-rule")) {
                    actions.perform { onEdit(if (posts) Draft.Post() else Draft.Keyword()) }
                }
            }
            if (posts) {
                itemsIndexed(filter.statuses, key = { _, post -> "post-" + post.id }) { index, post ->
                    Row(Modifier.fillMaxWidth().padding(start = TackleSpacing.screenEdge), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            post.statusId,
                            returnFocus(index + FIRST_RULE_INDEX).weight(1f).testTag("filter-post-${post.id}")
                                .focusProperties { canFocus = enabled }.focusable(enabled),
                            style = MaterialTheme.typography.bodyLarge,
                        )
                        RemoveRule(post.statusId, stringResource(Res.string.filters_remove_post, post.statusId), enabled) {
                            actions.perform { onRemovePost(post.id) }
                        }
                    }
                }
            } else {
                itemsIndexed(filter.keywords, key = { _, word -> "word-" + word.id }) { index, word ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(
                            returnFocus(index + FIRST_RULE_INDEX).weight(1f).testTag("filter-keyword-${word.id}")
                                .focusProperties { canFocus = enabled }.clickable(enabled = enabled, role = Role.Button) {
                                    actions.perform {
                                        state.rememberAnchor()
                                        onEdit(Draft.Keyword(word))
                                    }
                                }.tackleActionSize().padding(start = TackleSpacing.screenEdge, top = 8.dp, bottom = 8.dp),
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Text(word.keyword, style = MaterialTheme.typography.bodyLarge)
                            if (word.wholeWord) Text(stringResource(Res.string.filters_whole), style = MaterialTheme.typography.bodySmall)
                        }
                        RemoveRule(word.keyword, stringResource(Res.string.filters_remove_word, word.keyword), enabled) {
                            actions.perform { onRemoveKeyword(word.id) }
                        }
                    }
                }
            }
            if (emptyTab) item {
                val empty = when {
                    filter.statuses.isEmpty() && filter.keywords.isEmpty() -> Res.string.filters_none
                    posts -> Res.string.filters_no_posts
                    else -> Res.string.filters_no_words
                }
                Text(stringResource(empty), Modifier.padding(TackleSpacing.screenEdge))
            }
        }
    }
}

@Composable
private fun RuleTab(label: String, selected: Boolean, enabled: Boolean, modifier: Modifier = Modifier, select: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier.selectable(selected, enabled = enabled, role = Role.Tab, onClick = select).tackleActionSize(),
        verticalArrangement = Arrangement.Bottom,
    ) {
        Text(
            label, Modifier.fillMaxWidth().padding(vertical = 12.dp), textAlign = TextAlign.Center,
            style = MaterialTheme.typography.labelLarge, color = if (selected) colors.primary else colors.onSurfaceVariant,
        )
        HorizontalDivider(thickness = 2.dp, color = if (selected) colors.primary else colors.outlineVariant)
    }
}

@Composable
private fun RemoveRule(label: String, question: String, enabled: Boolean, remove: () -> Unit) {
    var confirm by remember(label) { mutableStateOf(false) }
    val description = stringResource(Res.string.filters_remove_rule, label)
    Box(
        Modifier.clickable(enabled = enabled, role = Role.Button) { confirm = true }
            .tackleActionSize().semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        AtlasGlyph(AtlasIcon.EDITOR_DELETE, tint = MaterialTheme.colorScheme.error)
    }
    if (confirm) FilterConfirmation(question, Res.string.common_delete) {
        if (it && confirm) remove()
        confirm = false
    }
}

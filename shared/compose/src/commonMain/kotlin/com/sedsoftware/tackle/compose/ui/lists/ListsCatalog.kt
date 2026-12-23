package com.sedsoftware.tackle.compose.ui.lists

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.compose.designsystem.control.ButtonPriority
import com.sedsoftware.tackle.compose.designsystem.control.ButtonSize
import com.sedsoftware.tackle.compose.designsystem.control.MessageAction
import com.sedsoftware.tackle.compose.designsystem.control.MulberryButton
import com.sedsoftware.tackle.compose.designsystem.control.compactButtonPadding
import com.sedsoftware.tackle.compose.designsystem.control.compactButtonStyle
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasGlyph
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasIcon
import com.sedsoftware.tackle.compose.designsystem.layout.TackleScreenLayout
import com.sedsoftware.tackle.compose.designsystem.state.MulberryEmpty
import com.sedsoftware.tackle.compose.designsystem.state.MulberryFailure
import com.sedsoftware.tackle.compose.designsystem.state.MulberryLoading
import com.sedsoftware.tackle.compose.designsystem.state.StatePlacement
import com.sedsoftware.tackle.compose.designsystem.theme.MulberryTheme
import com.sedsoftware.tackle.compose.designsystem.theme.TackleShapes
import com.sedsoftware.tackle.compose.designsystem.theme.tabIndicator
import com.sedsoftware.tackle.domain.model.MastodonList
import com.sedsoftware.tackle.root.ListsComponent
import com.sedsoftware.tackle.root.ListsComponent.Model
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.common_retry
import tackle.shared.compose.generated.resources.explore_loading
import tackle.shared.compose.generated.resources.lists_done
import tackle.shared.compose.generated.resources.lists_edit_action
import tackle.shared.compose.generated.resources.lists_edit_named
import tackle.shared.compose.generated.resources.lists_empty
import tackle.shared.compose.generated.resources.lists_failed
import tackle.shared.compose.generated.resources.lists_hidden_posts
import tackle.shared.compose.generated.resources.lists_manage
import tackle.shared.compose.generated.resources.lists_members
import tackle.shared.compose.generated.resources.lists_members_title
import tackle.shared.compose.generated.resources.lists_new
import tackle.shared.compose.generated.resources.lists_open
import tackle.shared.compose.generated.resources.lists_title
import tackle.shared.compose.generated.resources.lists_unsupported
import tackle.shared.compose.generated.resources.status_content_description_back

@Composable
internal fun ListsCatalog(
    component: ListsComponent,
    model: Model,
    state: LazyListState,
    rows: ListRows,
    back: FocusRequester,
) {
    val create = { component.onEdit(null) }
    MulberryTheme {
        TackleScreenLayout(
            modifier = Modifier.onPreviewKeyEvent {
                if (it.key == Key.Escape && model.editor == null) {
                    if (it.type == KeyEventType.KeyUp) component.onBack()
                    true
                } else false
            },
            topBar = { CatalogHeader(component, model, back, create) },
        ) {
            Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                Column(Modifier.widthIn(max = 640.dp).fillMaxWidth()) {
                    if (model.busy && model.editor == null) LinearProgressIndicator(Modifier.fillMaxWidth())
                    if (model.changeFailed && model.editor == null) ChangeError()
                    when {
                        model.loading -> MulberryLoading(stringResource(Res.string.explore_loading), StatePlacement.Screen)
                        model.failed -> key(model.failureId) {
                            MulberryFailure(
                                stringResource(Res.string.lists_title), stringResource(Res.string.lists_failed),
                                MessageAction(stringResource(Res.string.common_retry)) { component.onRetryRead(model.failureId) },
                                StatePlacement.Screen,
                            )
                        }
                        model.capabilities?.lists != true -> Notice(Res.string.lists_unsupported)
                        else -> rows.Restore(state, model.lists, 0, back) { modifier ->
                            if (model.lists.isEmpty()) {
                                Notice(Res.string.lists_empty, MessageAction(stringResource(Res.string.lists_new), create))
                            } else {
                                LazyColumn(Modifier.fillMaxSize().testTag("lists-rows"), state) {
                                    items(model.lists, key = { it.id }) { list ->
                                        CatalogRow(component, model, list, modifier, rows.fromMembers, {
                                            rows.capture(state, list.id)
                                            component.onOpen(list.id)
                                        }, {
                                            rows.capture(state, list.id, members = true)
                                            component.onMembers(list.id)
                                        })
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        model.editor?.let { editor -> key(editor.instance) { ListEditorSheet(component, model, editor) } }
    }
}

@Composable
private fun Notice(message: org.jetbrains.compose.resources.StringResource, action: MessageAction? = null) {
    MulberryEmpty(
        stringResource(Res.string.lists_title), stringResource(message), StatePlacement.Screen,
        action = action, icon = AtlasIcon.HOME_LISTS,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CatalogHeader(component: ListsComponent, model: Model, back: FocusRequester, create: () -> Unit) {
    val backLabel = stringResource(Res.string.status_content_description_back)
    val createLabel = stringResource(Res.string.lists_new)
    Column(Modifier.fillMaxWidth().statusBarsPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
        FlowRow(
            Modifier.widthIn(max = 640.dp).fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    component::onBack,
                    Modifier.testTag("lists-back").focusRequester(back).size(48.dp).semantics { contentDescription = backLabel },
                ) { AtlasGlyph(AtlasIcon.EDITOR_BACK) }
                Text(
                    stringResource(Res.string.lists_title), Modifier.padding(horizontal = 6.dp).semantics { heading() },
                    style = MaterialTheme.typography.titleLarge,
                )
            }
            if (model.lists.isNotEmpty()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ManageButton(component, model)
                    IconButton(
                        create, Modifier.testTag("lists-new").size(48.dp).semantics { contentDescription = createLabel },
                        enabled = !model.busy,
                    ) { AtlasGlyph(AtlasIcon.EDITOR_ADD, tint = MaterialTheme.colorScheme.primary) }
                }
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}

@Composable
private fun ManageButton(component: ListsComponent, model: Model) {
    val manage = stringResource(Res.string.lists_manage)
    val done = stringResource(Res.string.lists_done)
    val focus = remember { FocusRequester() }
    var previous by remember { mutableStateOf(model.managing) }
    LaunchedEffect(model.managing) {
        if (previous != model.managing) focus.requestFocus()
        previous = model.managing
    }
    // Reserve both labels so toggling never changes the header's line count.
    val measure = rememberTextMeasurer()
    val style = compactButtonStyle()
    val width = maxOf(measure.measure(manage, style).size.width, measure.measure(done, style).size.width)
    val tint = if (model.managing) Modifier.background(MaterialTheme.colorScheme.tabIndicator, TackleShapes.control) else Modifier
    MulberryButton(
        if (model.managing) done else manage, component::onToggleManage,
        Modifier.testTag("lists-manage").focusRequester(focus).semantics { selected = model.managing }
            .widthIn(min = with(LocalDensity.current) { width.toDp() } + compactButtonPadding * 2).then(tint),
        ButtonSize.Compact, ButtonPriority.Text, enabled = !model.busy,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CatalogRow(
    component: ListsComponent,
    model: Model,
    list: MastodonList,
    rowFocus: @Composable (String) -> Modifier,
    fromMembers: Boolean,
    open: () -> Unit,
    showMembers: () -> Unit,
) {
    val label = stringResource(Res.string.lists_open)
    val focus = rowFocus(list.id)
    val restoreMembers = fromMembers && model.managing
    val title = if (restoreMembers) Modifier else focus
    val member = if (restoreMembers) focus else Modifier
    // Keep the title and actions in one keyed item. LazyListState anchors the first
    // visible ID and its pixel offset even when every preceding item changes height.
    Column {
        Column(
            title.testTag("lists-open-${list.id}").fillMaxWidth()
                .clickable(enabled = !model.busy, role = Role.Button, onClickLabel = label, onClick = open)
                .heightIn(min = 48.dp).padding(horizontal = 16.dp, vertical = 9.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
        ) {
            Text(list.title, style = MaterialTheme.typography.titleMedium)
            if (list.exclusive == true) Text(
                stringResource(Res.string.lists_hidden_posts), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (model.managing) {
            val members = stringResource(Res.string.lists_members_title, list.title)
            val change = stringResource(Res.string.lists_edit_named, list.title)
            FlowRow(Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
                MulberryButton(
                    stringResource(Res.string.lists_members), showMembers,
                    member.testTag("lists-members-${list.id}").semantics { contentDescription = members },
                    ButtonSize.Compact, ButtonPriority.Text, enabled = !model.busy,
                )
                MulberryButton(
                    stringResource(Res.string.lists_edit_action), { component.onEdit(list.id) },
                    Modifier.testTag("lists-edit-${list.id}").semantics { contentDescription = change },
                    ButtonSize.Compact, ButtonPriority.Text, enabled = !model.busy,
                )
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        }
    }
}

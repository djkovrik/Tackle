package com.sedsoftware.tackle.compose.ui.discover

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.arkivanov.decompose.extensions.compose.subscribeAsState
import com.sedsoftware.tackle.compose.designsystem.control.ButtonPriority
import com.sedsoftware.tackle.compose.designsystem.control.ButtonSize
import com.sedsoftware.tackle.compose.designsystem.control.MessageAction
import com.sedsoftware.tackle.compose.designsystem.control.MulberryButton
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasGlyph
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasIcon
import com.sedsoftware.tackle.compose.designsystem.layout.TackleScreenLayout
import com.sedsoftware.tackle.compose.designsystem.state.MulberryFailure
import com.sedsoftware.tackle.compose.designsystem.state.MulberryLoading
import com.sedsoftware.tackle.compose.designsystem.state.MulberryPageFailure
import com.sedsoftware.tackle.compose.designsystem.state.StatePlacement
import com.sedsoftware.tackle.compose.designsystem.theme.MulberryTheme
import com.sedsoftware.tackle.compose.designsystem.theme.TackleShapes
import com.sedsoftware.tackle.compose.designsystem.theme.onWarningContainer
import com.sedsoftware.tackle.compose.designsystem.theme.warningContainer
import com.sedsoftware.tackle.compose.ui.reactions.Identity
import com.sedsoftware.tackle.compose.ui.reactions.PreserveRowOffset
import com.sedsoftware.tackle.compose.ui.reactions.Retry
import com.sedsoftware.tackle.compose.widget.TackleButton
import com.sedsoftware.tackle.compose.widget.TackleTextField
import com.sedsoftware.tackle.discover.collections.CollectionsComponent
import com.sedsoftware.tackle.discover.collections.CollectionsComponent.Feedback
import com.sedsoftware.tackle.discover.collections.CollectionsComponent.Model
import com.sedsoftware.tackle.discover.collections.CollectionsComponent.Section
import com.sedsoftware.tackle.domain.model.AccountCollection
import com.sedsoftware.tackle.domain.model.CollectionDraft
import com.sedsoftware.tackle.domain.model.FeatureApproval
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.collections_add
import tackle.shared.compose.generated.resources.collections_address
import tackle.shared.compose.generated.resources.collections_create
import tackle.shared.compose.generated.resources.collections_denied
import tackle.shared.compose.generated.resources.collections_description
import tackle.shared.compose.generated.resources.collections_discoverable
import tackle.shared.compose.generated.resources.collections_done
import tackle.shared.compose.generated.resources.collections_duplicate
import tackle.shared.compose.generated.resources.collections_edit
import tackle.shared.compose.generated.resources.collections_empty
import tackle.shared.compose.generated.resources.collections_empty_featured
import tackle.shared.compose.generated.resources.collections_featured
import tackle.shared.compose.generated.resources.collections_full
import tackle.shared.compose.generated.resources.collections_invalid
import tackle.shared.compose.generated.resources.collections_load_failed
import tackle.shared.compose.generated.resources.collections_lookup
import tackle.shared.compose.generated.resources.collections_lookup_failed
import tackle.shared.compose.generated.resources.collections_manage
import tackle.shared.compose.generated.resources.collections_manual
import tackle.shared.compose.generated.resources.collections_mine
import tackle.shared.compose.generated.resources.collections_name
import tackle.shared.compose.generated.resources.collections_new
import tackle.shared.compose.generated.resources.collections_paused
import tackle.shared.compose.generated.resources.collections_request
import tackle.shared.compose.generated.resources.collections_save
import tackle.shared.compose.generated.resources.collections_save_failed
import tackle.shared.compose.generated.resources.collections_saved
import tackle.shared.compose.generated.resources.collections_sensitive
import tackle.shared.compose.generated.resources.collections_title
import tackle.shared.compose.generated.resources.collections_unlisted
import tackle.shared.compose.generated.resources.collections_unsupported
import tackle.shared.compose.generated.resources.common_retry
import tackle.shared.compose.generated.resources.explore_loading
import tackle.shared.compose.generated.resources.reactions_load_more
import tackle.shared.compose.generated.resources.status_content_description_back

@Composable
internal fun CollectionsContent(component: CollectionsComponent, onAccount: (String) -> Unit, modifier: Modifier = Modifier) {
    val model by component.model.subscribeAsState()
    key(component) {
        val catalog = key(model.section) { rememberLazyListState() }
        val backFocus = remember { FocusRequester() }
        var anchor by rememberSaveable { mutableStateOf<String?>(null) }
        var offset by rememberSaveable { androidx.compose.runtime.mutableIntStateOf(0) }
        var originIndex by rememberSaveable { androidx.compose.runtime.mutableIntStateOf(0) }
        var origin by rememberSaveable { mutableStateOf<String?>(null) }
        val members = key(model.detailId) { rememberLazyListState() }
        MulberryTheme {
            TackleScreenLayout(modifier, topBar = { CollectionsBar(component, model, backFocus) }) {
                Column(Modifier.fillMaxSize().imePadding(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.weight(1f).widthIn(max = 640.dp).fillMaxWidth()) {
                        val selected = model.selected
                        when {
                            model.inputPaused || model.draft != null -> CollectionInput(component, model)
                            selected != null -> key(selected.id) {
                                CollectionDetail(component, model, selected, members, onAccount)
                            }
                            model.available && model.detailId == null -> CollectionCatalog(
                                component, model, catalog, origin, originIndex, backFocus, anchor, offset,
                            ) { id ->
                                origin = id
                                if (id != null) {
                                    originIndex = model.collections.indexOfFirst { it.id == id }
                                    anchor = model.collections.getOrNull(catalog.firstVisibleItemIndex)?.id
                                    offset = catalog.firstVisibleItemScrollOffset
                                    component.onOpen(id)
                                }
                            }
                            model.feedback == Feedback.LOAD_FAILED -> CollectionFailure(component)
                            !model.busy -> Text(stringResource(Res.string.collections_unsupported), Modifier.padding(16.dp))
                        }
                    }
                    if (model.busy) MulberryLoading(stringResource(Res.string.explore_loading), StatePlacement.Embedded)
                    FeedbackMessage(model.feedback)
                }
            }
        }
    }
}

private val Model.mine: Boolean get() = available && ownProfile && section == Section.PROFILE && detailId == null

@Composable
private fun CollectionsBar(component: CollectionsComponent, model: Model, backFocus: FocusRequester) {
    val title = when {
        model.draft != null -> stringResource(if (model.selected == null) Res.string.collections_new else Res.string.collections_edit)
        else -> model.selected?.name ?: stringResource(Res.string.collections_title)
    }
    val back = stringResource(Res.string.status_content_description_back)
    val create = stringResource(Res.string.collections_create)
    Column(Modifier.fillMaxWidth().statusBarsPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(
            Modifier.widthIn(max = 640.dp).fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(component::onClose, Modifier.focusRequester(backFocus).size(48.dp).semantics { contentDescription = back }) {
                AtlasGlyph(AtlasIcon.EDITOR_BACK)
            }
            Text(
                title, Modifier.weight(1f).padding(horizontal = 6.dp).semantics { heading() },
                style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
            if (model.draft == null && model.mine && model.collections.isNotEmpty()) {
                IconButton(
                    { component.onEdit(CollectionDraft("")) },
                    Modifier.size(48.dp).semantics { contentDescription = create }, enabled = !model.busy,
                ) { AtlasGlyph(AtlasIcon.EDITOR_ADD, tint = MaterialTheme.colorScheme.primary) }
            }
            if (model.draft == null && model.available && model.ownCollection) {
                MulberryButton(
                    stringResource(if (model.managing) Res.string.collections_done else Res.string.collections_manage),
                    { if (component.model.value == model) component.onToggleManage() },
                    Modifier.testTag("collections.manage").semantics { selected = model.managing },
                    ButtonSize.Compact, ButtonPriority.Text, enabled = !model.busy,
                )
            }
        }
        val catalog = model.draft == null && model.detailId == null
        if (model.ownProfile && model.available && catalog) {
            Box(Modifier.widthIn(max = 640.dp)) {
                ExploreTabs(listOf(Res.string.collections_mine, Res.string.collections_featured), model.section.ordinal) {
                    component.onSection(Section.entries[it])
                }
            }
        }
    }
}

@Composable
private fun CollectionInput(component: CollectionsComponent, model: Model) {
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 20.dp), contentPadding = PaddingValues(vertical = 12.dp)) {
        item {
            if (model.inputPaused) Retry(stringResource(Res.string.collections_paused), component::onRetry, enabled = !model.busy)
            val draft = model.draft
            if (draft != null) Editor(component, model, draft)
            else if (model.address.isNotBlank()) Text(model.address)
        }
    }
}

@Composable
private fun CollectionFailure(component: CollectionsComponent) {
    MulberryFailure(
        stringResource(Res.string.collections_title), stringResource(Res.string.collections_load_failed),
        MessageAction(stringResource(Res.string.common_retry), component::onRetry), StatePlacement.Screen,
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CollectionCatalog(
    component: CollectionsComponent,
    model: Model,
    state: LazyListState,
    origin: String?,
    originIndex: Int,
    backFocus: FocusRequester,
    anchor: String?,
    offset: Int,
    open: (String?) -> Unit,
) {
    val currentOpen by androidx.compose.runtime.rememberUpdatedState(open)
    val focus = remember { FocusRequester() }
    var target by remember(origin) { mutableStateOf(origin) }
    LaunchedEffect(origin) {
        if (origin == null) return@LaunchedEffect
        withFrameNanos { }
        val saved = model.collections.indexOfFirst { it.id == anchor }
        if (saved >= 0) state.scrollToItem(saved, offset)
        val index = model.collections.indexOfFirst { it.id == origin }.takeIf { it >= 0 } ?: originIndex
        target = state.layoutInfo.visibleItemsInfo.filter { it.key is String }
            .minByOrNull { kotlin.math.abs(it.index - index) }?.key as? String
        withFrameNanos { }
        if (target != null && state.layoutInfo.visibleItemsInfo.any { it.key == target }) {
            focus.requestFocus()
        } else {
            backFocus.requestFocus()
        }
        withFrameNanos { }
        currentOpen(null)
    }
    if (model.collections.isEmpty() && !model.hasMore) {
        when {
            model.busy -> return
            model.feedback == Feedback.LOAD_FAILED -> CollectionFailure(component)
            else -> {
                val label = if (model.section == Section.FEATURED) Res.string.collections_empty_featured else Res.string.collections_empty
                Column(
                    Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(stringResource(label))
                    if (model.mine) MulberryButton(
                        stringResource(Res.string.collections_create), { component.onEdit(CollectionDraft("")) },
                        size = ButtonSize.Compact, priority = ButtonPriority.Text, icon = AtlasIcon.EDITOR_ADD,
                    )
                }
            }
        }
        return
    }
    CompositionLocalProvider(LocalBringIntoViewSpec provides if (origin != null) PreserveRowOffset else LocalBringIntoViewSpec.current) {
        LazyColumn(Modifier.fillMaxSize().testTag("collections.catalog"), state) {
            items(model.collections, key = { it.id }) { row ->
                val modifier = if (target == row.id) Modifier.focusRequester(focus) else Modifier
                CatalogRow(row, !model.busy, { open(row.id) }, modifier)
            }
            item {
                when {
                    model.feedback == Feedback.LOAD_FAILED -> MulberryPageFailure(
                        stringResource(Res.string.collections_load_failed),
                        MessageAction(stringResource(Res.string.common_retry), component::onRetry),
                    )
                    model.hasMore -> MulberryButton(
                        stringResource(Res.string.reactions_load_more), component::onLoadMore,
                        enabled = !model.busy, priority = ButtonPriority.Text,
                    )
                }
            }
        }
    }
}

@Composable
private fun CatalogRow(row: AccountCollection, enabled: Boolean, open: () -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier.fillMaxWidth().testTag("collections.row.${row.id}")
            .clickable(enabled = enabled, role = Role.Button, onClick = open)
            .heightIn(min = 48.dp).padding(horizontal = 16.dp, vertical = 9.dp),
        verticalArrangement = Arrangement.spacedBy(1.dp),
    ) {
        Text(row.name, style = MaterialTheme.typography.titleMedium)
        if (row.sensitive) {
            Text(
                stringResource(Res.string.collections_sensitive),
                Modifier.background(colors.warningContainer, TackleShapes.control).padding(horizontal = 6.dp, vertical = 2.dp),
                style = MaterialTheme.typography.labelLarge, color = colors.onWarningContainer,
            )
        } else if (row.description.isNotBlank()) {
            Text(row.description, style = MaterialTheme.typography.labelLarge, color = colors.onSurfaceVariant)
        }
        if (!row.discoverable) Unlisted()
    }
}

@Composable
internal fun Unlisted() {
    Text(
        stringResource(Res.string.collections_unlisted), style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun FeedbackMessage(feedback: Feedback?) {
    val message = when (feedback) {
        Feedback.LOOKUP_FAILED -> Res.string.collections_lookup_failed
        Feedback.SAVE_FAILED -> Res.string.collections_save_failed
        Feedback.INVALID_DRAFT -> Res.string.collections_invalid
        Feedback.SAVED -> Res.string.collections_saved
        else -> return
    }
    Text(
        stringResource(message),
        color = if (feedback == Feedback.SAVED) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }.padding(vertical = 8.dp),
    )
}

@Composable
internal fun AccountPicker(component: CollectionsComponent, model: Model, selected: AccountCollection) {
    Column(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        TackleTextField(
            model.address, component::onAddressChange, Modifier.fillMaxWidth(), enabled = !model.busy,
            singleLine = true, label = { Text(stringResource(Res.string.collections_address)) },
        )
        TextButton({ component.onLookup(model.address) }, enabled = !model.busy && model.address.trim().removePrefix("@").isNotBlank()) {
            Text(stringResource(Res.string.collections_lookup))
        }
        model.candidate?.let { account ->
            Identity(account, Modifier.fillMaxWidth())
            val manual = account.featureApproval == FeatureApproval.MANUAL
            val message = when {
                account.featureApproval == FeatureApproval.DENIED -> Res.string.collections_denied
                selected.items.any { it.accountId == account.id } -> Res.string.collections_duplicate
                !model.canAdd -> Res.string.collections_full
                manual -> Res.string.collections_manual
                else -> null
            }
            if (message != null) Text(stringResource(message))
            if (model.canAdd) TackleButton(
                stringResource(if (manual) Res.string.collections_request else Res.string.collections_add),
                onClick = component::onAdd, enabled = !model.busy,
            )
        }
    }
}

@Composable
private fun Editor(component: CollectionsComponent, model: Model, draft: CollectionDraft) {
    val disabled = model.busy || !model.available
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        TackleTextField(
            draft.name, { component.onEdit(draft.copy(name = it)) }, Modifier.fillMaxWidth(),
            enabled = !disabled, singleLine = true, label = { Text(stringResource(Res.string.collections_name)) },
        )
        TackleTextField(
            draft.description, { component.onEdit(draft.copy(description = it)) }, Modifier.fillMaxWidth(),
            enabled = !disabled, minLines = 2, label = { Text(stringResource(Res.string.collections_description)) },
        )
        Flag(Res.string.collections_discoverable, draft.discoverable, disabled) { component.onEdit(draft.copy(discoverable = it)) }
        if (!draft.discoverable) Text(stringResource(Res.string.collections_unlisted), style = MaterialTheme.typography.bodySmall)
        Flag(Res.string.collections_sensitive, draft.sensitive, disabled) { component.onEdit(draft.copy(sensitive = it)) }
        TackleButton(
            stringResource(Res.string.collections_save), Modifier.fillMaxWidth(),
            onClick = { if (model.selected == null) component.onCreate(draft) else component.onUpdate(draft) },
            enabled = !disabled && draft.name.isNotBlank(),
        )
    }
}

@Composable
private fun Flag(label: StringResource, checked: Boolean, busy: Boolean, change: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().toggleable(checked, !busy, Role.Checkbox, change).heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked, onCheckedChange = null, enabled = !busy)
        Text(stringResource(label), Modifier.padding(start = 12.dp))
    }
}

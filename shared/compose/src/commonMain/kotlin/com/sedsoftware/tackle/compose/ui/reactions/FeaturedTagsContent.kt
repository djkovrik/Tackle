package com.sedsoftware.tackle.compose.ui.reactions

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.arkivanov.decompose.extensions.compose.subscribeAsState
import com.sedsoftware.tackle.compose.designsystem.control.ButtonPriority
import com.sedsoftware.tackle.compose.designsystem.control.MessageAction
import com.sedsoftware.tackle.compose.designsystem.control.MulberryButton
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasGlyph
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasIcon
import com.sedsoftware.tackle.compose.designsystem.layout.TackleScreenLayout
import com.sedsoftware.tackle.compose.designsystem.state.MulberryLoading
import com.sedsoftware.tackle.compose.designsystem.state.MulberryPageFailure
import com.sedsoftware.tackle.compose.designsystem.state.StatePlacement
import com.sedsoftware.tackle.compose.designsystem.theme.MulberryTheme
import com.sedsoftware.tackle.compose.designsystem.theme.TackleSpacing
import com.sedsoftware.tackle.compose.designsystem.theme.tabIndicator
import com.sedsoftware.tackle.compose.designsystem.theme.tackleActionSize
import com.sedsoftware.tackle.root.FeaturedTagsComponent
import com.sedsoftware.tackle.root.FeaturedTagsComponent.Model
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.common_retry
import tackle.shared.compose.generated.resources.edit_saving
import tackle.shared.compose.generated.resources.feature_duplicate
import tackle.shared.compose.generated.resources.feature_expired
import tackle.shared.compose.generated.resources.feature_hint
import tackle.shared.compose.generated.resources.feature_invalid
import tackle.shared.compose.generated.resources.feature_loading
import tackle.shared.compose.generated.resources.feature_suggest
import tackle.shared.compose.generated.resources.featured_empty
import tackle.shared.compose.generated.resources.featured_error
import tackle.shared.compose.generated.resources.featured_remove
import tackle.shared.compose.generated.resources.featured_suggestions
import tackle.shared.compose.generated.resources.featured_suggestions_error
import tackle.shared.compose.generated.resources.profile_featured_tags

@Composable
internal fun FeaturedTagsContent(component: FeaturedTagsComponent) = MulberryTheme {
    val model by component.model.subscribeAsState()
    TackleScreenLayout(
        modifier = Modifier.imePadding().featureBack(component::onBack),
        topBar = { ReactionBar(Res.string.profile_featured_tags, component::onBack, enabled = !model.busy) },
    ) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            when {
                model.expired -> Text(stringResource(Res.string.feature_expired), Modifier.padding(16.dp))
                model.failed -> MulberryPageFailure(
                    stringResource(Res.string.featured_error), MessageAction(stringResource(Res.string.common_retry), component::onRetry),
                )
                else -> TagEditor(component, model)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TagEditor(component: FeaturedTagsComponent, model: Model) = Column(Modifier.fillMaxWidth()) {
    val draft = remember { FeatureDraft() }
    TagFocus(model, draft)
    TagInput(component, model, draft)
    val edge = Modifier.padding(horizontal = TackleSpacing.screenEdge)
    Text(
        stringResource(Res.string.feature_hint), edge.padding(vertical = 12.dp),
        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    FlowRow(edge.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        model.tags.forEach { tag ->
            key(tag.id) {
                TagAction(tag.name, true, !model.busy && !model.loading, rememberFeatureFocus(draft, tag.id)) {
                    component.onRemove(tag.id, model)
                }
            }
        }
    }
    if (model.tags.isEmpty() && !model.loading) Text(stringResource(Res.string.featured_empty), edge)
    when {
        model.loading -> MulberryLoading(stringResource(Res.string.feature_loading), StatePlacement.Embedded)
        model.suggestionsFailed && !model.busy -> MulberryPageFailure(
            stringResource(Res.string.featured_suggestions_error),
            MessageAction(stringResource(Res.string.common_retry), component::onRetry),
        )
        model.suggestions.isNotEmpty() -> RecentTags(component, model, draft)
    }
    model.tags.firstOrNull { it.id == model.removalId }?.let { tag ->
        FeatureRemovalDialog(
            FeatureRemoval(tag.name, true, model.busy, model.changeFailed, model.checking, model.failureCount),
            { component.onCancelRemove(model) },
        ) {
            if (model.changeFailed) component.onRetryChange(model) else component.onConfirmRemove(tag.id, model)
        }
    }
}

@Composable
private fun TagFocus(model: Model, draft: FeatureDraft) {
    var previous by remember { mutableStateOf(model) }
    LaunchedEffect(model) {
        val before = previous
        previous = model
        draft.focusRetry = model.changeFailed && before.failureCount != model.failureCount
        when {
            before.removalId != null && model.removalId == null -> {
                val index = before.tags.indexOfFirst { it.id == before.removalId }.coerceAtMost(model.tags.lastIndex)
                draft.focusId = model.tags.getOrNull(index)?.id
                draft.focusEditor = draft.focusId == null
            }
            before.successCount != model.successCount -> {
                draft.focusId = model.tags.firstOrNull { tag -> before.tags.none { it.id == tag.id } }?.id
                draft.focusEditor = draft.focusId == null
            }
            before.adding != model.adding -> draft.focusEditor = true
            before.loading && !model.loading && before.tags.isNotEmpty() -> {
                draft.focusId = model.suggestions.firstOrNull()?.let { "recent:$it" }
                draft.focusEditor = draft.focusId == null
            }
        }
    }
}

@Composable
private fun TagInput(component: FeaturedTagsComponent, model: Model, draft: FeatureDraft) {
    val text = model.draft
    val tag = text.trim().removePrefix("#")
    val failed = model.changeFailed && model.failedAddition != null && !model.fromSuggestion
    val validation = when {
        tag.isEmpty() || tag.any { it.isWhitespace() || it == '#' } -> Res.string.feature_invalid
        model.tags.any { it.name.equals(tag, ignoreCase = true) } -> Res.string.feature_duplicate
        else -> null
    }
    FeatureInput(
        draft = draft,
        state = FeatureInputState(
            text = text,
            tag = true,
            adding = model.adding,
            enabled = !model.loading && !model.busy,
            busy = model.busy,
            submitting = model.busy && model.removalId == null && !model.fromSuggestion,
            failureCount = model.failureCount,
            failed = failed,
            checking = model.checking,
            validation = validation,
        ),
        open = component::onOpenAdd,
        cancel = { component.onCancelAdd(model) },
        edit = { component.onEditDraft(it, model) },
        submit = {
            if (component.model.value === model) {
                if (failed) component.onRetryChange(model) else component.onAdd(text, model)
            }
        },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RecentTags(component: FeaturedTagsComponent, model: Model, draft: FeatureDraft) {
    Column(Modifier.fillMaxWidth().padding(TackleSpacing.screenEdge), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            stringResource(Res.string.featured_suggestions), Modifier.semantics { heading() },
            style = MaterialTheme.typography.titleMedium,
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            model.suggestions.forEach { name ->
                key(name) {
                    TagAction(name, false, !model.busy, rememberFeatureFocus(draft, "recent:$name")) {
                        component.onSuggestion(name, model)
                    }
                }
            }
        }
        if (model.busy && model.fromSuggestion) MulberryLoading(stringResource(Res.string.edit_saving), StatePlacement.Embedded)
        if (model.changeFailed && model.fromSuggestion) {
            val retry = remember { FocusRequester() }
            Text("#${model.failedAddition}", style = MaterialTheme.typography.titleMedium)
            FeatureError(model.checking)
            key(model.checking, model.failureCount) {
                MulberryButton(
                    stringResource(Res.string.common_retry), { component.onRetryChange(model) },
                    Modifier.focusRequester(retry).testTag("feature.retry"), priority = ButtonPriority.Text,
                )
                LaunchedEffect(Unit) {
                    withFrameNanos { }
                    retry.requestFocus()
                }
            }
        }
    }
}

@Composable
private fun TagAction(name: String, selected: Boolean, enabled: Boolean, focus: FocusRequester, action: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val tint = if (selected) colors.primary else colors.onSecondaryContainer
    val fill = if (selected) colors.tabIndicator else colors.secondaryContainer
    val label = if (selected) stringResource(Res.string.featured_remove, "#$name") else stringResource(Res.string.feature_suggest, name)
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(16.dp)
    val ring = if (focused) Modifier.border(2.dp, colors.primary, shape) else Modifier
    Row(
        Modifier.focusRequester(focus).onFocusChanged { focused = it.isFocused }.clip(shape)
            .semantics { contentDescription = label }.clickable(enabled = enabled, role = Role.Button, onClick = action)
            .tackleActionSize().then(ring).background(fill, shape).padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        if (!selected) AtlasGlyph(AtlasIcon.EDITOR_ADD, Modifier.size(18.dp), tint)
        Text("#$name", Modifier.weight(1f, fill = false), style = MaterialTheme.typography.bodyMedium, color = tint)
        if (selected) AtlasGlyph(AtlasIcon.ATTACHMENT_CANCEL, Modifier.size(18.dp), tint)
    }
}

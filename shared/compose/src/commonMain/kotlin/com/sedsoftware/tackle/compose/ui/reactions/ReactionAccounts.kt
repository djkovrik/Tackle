package com.sedsoftware.tackle.compose.ui.reactions

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.compose.designsystem.control.ButtonPriority
import com.sedsoftware.tackle.compose.designsystem.control.MessageAction
import com.sedsoftware.tackle.compose.designsystem.control.MulberryButton
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasGlyph
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasIcon
import com.sedsoftware.tackle.compose.designsystem.layout.TackleScreenLayout
import com.sedsoftware.tackle.compose.designsystem.state.MulberryEmpty
import com.sedsoftware.tackle.compose.designsystem.state.MulberryLoading
import com.sedsoftware.tackle.compose.designsystem.state.MulberryPageFailure
import com.sedsoftware.tackle.compose.designsystem.state.StatePlacement
import com.sedsoftware.tackle.compose.designsystem.theme.MulberryTheme
import com.sedsoftware.tackle.compose.designsystem.theme.TackleShapes
import com.sedsoftware.tackle.compose.designsystem.theme.TackleSpacing
import com.sedsoftware.tackle.compose.widget.TackleImage
import com.sedsoftware.tackle.domain.model.Account
import com.sedsoftware.tackle.root.ReactionsComponent
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.common_retry
import tackle.shared.compose.generated.resources.reactions_boosts
import tackle.shared.compose.generated.resources.reactions_empty
import tackle.shared.compose.generated.resources.reactions_error
import tackle.shared.compose.generated.resources.reactions_favourites
import tackle.shared.compose.generated.resources.reactions_load_more
import tackle.shared.compose.generated.resources.reactions_loading
import tackle.shared.compose.generated.resources.status_content_description_back

@Composable
internal fun ReactionAccounts(component: ReactionsComponent, model: ReactionsComponent.Model) = MulberryTheme {
    val title = model.section?.title() ?: if (model.reblogs) Res.string.reactions_boosts else Res.string.reactions_favourites
    TackleScreenLayout(topBar = { ReactionBar(title, component::onBack) }) {
        AccountList(component, model)
    }
}

@Composable
internal fun ReactionBar(title: StringResource, back: () -> Unit, enabled: Boolean = true) {
    val label = stringResource(Res.string.status_content_description_back)
    Row(
        Modifier.fillMaxWidth().statusBarsPadding().heightIn(min = 56.dp).padding(end = TackleSpacing.screenEdge),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = back, enabled = enabled, modifier = Modifier.semantics { contentDescription = label }) {
            AtlasGlyph(AtlasIcon.EDITOR_BACK)
        }
        Text(stringResource(title), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
    }
}

// Restoring a clipped row must not automatically scroll it into full view on focus.
@OptIn(ExperimentalFoundationApi::class)
internal object PreserveRowOffset : BringIntoViewSpec {
    override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float) = 0f
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun AccountList(
    component: ReactionsComponent,
    model: ReactionsComponent.Model,
    state: LazyListState = rememberLazyListState(),
    empty: StringResource = Res.string.reactions_empty,
    header: (@Composable () -> Unit)? = null,
    remove: (@Composable (Account) -> Unit)? = null,
) {
    val target = model.returnRow
    val complete = !model.loading && !model.hasMore && !model.failed
    val index = target?.let { row -> model.accounts.indexOfFirst { it.id == row.id } }
    var positioned by remember(target, index) { mutableStateOf(false) }
    if (target != null && index != null && index >= 0) {
        LaunchedEffect(target, index) {
            // Keep the selected account at its original viewport coordinate, including a partial first row.
            state.scrollToItem(if (header == null) index else index + 1, -target.offsetPx)
            positioned = true
        }
    } else if (target != null && complete) {
        LaunchedEffect(target) { component.onRowRestored(target) }
    }
    if (header == null && complete && model.accounts.isEmpty()) {
        MulberryEmpty(stringResource(empty), null, StatePlacement.Screen, icon = AtlasIcon.TAB_PROFILE)
        return
    }
    val reveal = if (positioned) PreserveRowOffset else LocalBringIntoViewSpec.current
    CompositionLocalProvider(LocalBringIntoViewSpec provides reveal) {
        LazyColumn(
            state = state,
            modifier = Modifier.fillMaxSize().testTag("reactions.list"),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (header != null) item { header() }
            items(model.accounts, key = { it.id }) { account ->
                val focus = remember { FocusRequester() }
                if (positioned && target != null && target.id == account.id) {
                    LaunchedEffect(target) {
                        if (focus.requestFocus(FocusDirection.Enter)) {
                            withFrameNanos { }
                            component.onRowRestored(target)
                        }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    AccountRow(account, !model.busy, Modifier.weight(1f).focusRequester(focus)) {
                        val row = state.layoutInfo.visibleItemsInfo.firstOrNull { it.key == account.id }
                        component.onAccountClick(account.id, row?.offset ?: 0)
                    }
                    remove?.invoke(account)
                }
            }
            item { AccountFooter(component, model, empty) }
        }
    }
}

@Composable
private fun AccountFooter(component: ReactionsComponent, model: ReactionsComponent.Model, empty: StringResource) {
    when {
        model.loading -> Box(Modifier.heightIn(min = TackleSpacing.minimumTarget), contentAlignment = Alignment.Center) {
            MulberryLoading(stringResource(Res.string.reactions_loading), StatePlacement.Embedded)
        }
        model.failed -> MulberryPageFailure(
            stringResource(Res.string.reactions_error),
            MessageAction(stringResource(Res.string.common_retry), component::onRetry),
        )
        model.hasMore -> MulberryButton(
            stringResource(Res.string.reactions_load_more), component::onLoadMore, priority = ButtonPriority.Text,
            enabled = !model.busy,
        )
        model.accounts.isEmpty() -> Text(stringResource(empty), Modifier.padding(TackleSpacing.screenEdge))
    }
}

@Composable
internal fun AccountRow(account: Account, modifier: Modifier = Modifier, open: () -> Unit) =
    AccountRow(account, true, modifier, open)

@Composable
internal fun AccountRow(account: Account, enabled: Boolean, modifier: Modifier = Modifier, open: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val ring = if (focused) Modifier.border(2.dp, MaterialTheme.colorScheme.primary, TackleShapes.control) else Modifier
    Box(
        modifier.fillMaxWidth().testTag("reactions.row.${account.id}").onFocusChanged { focused = it.isFocused }
            .focusProperties { canFocus = enabled }.clickable(enabled = enabled, role = Role.Button, onClick = open).then(ring),
    ) {
        AccountIdentity(account)
        HorizontalDivider(Modifier.align(Alignment.BottomStart).padding(start = 64.dp), thickness = 1.dp)
    }
}

@Composable
internal fun AccountIdentity(account: Account, trailing: @Composable () -> Unit = {}) {
    val name = account.displayName.ifBlank { account.username }
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = TackleSpacing.screenEdge, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(36.dp).clip(TackleShapes.avatar).background(MaterialTheme.colorScheme.secondaryContainer)
                .clearAndSetSemantics {},
            contentAlignment = Alignment.Center,
        ) {
            val image = account.avatarStatic.profileImage("avatars")
            if (image == null) {
                Text(
                    name.initial(), color = MaterialTheme.colorScheme.onSecondaryContainer,
                    style = MaterialTheme.typography.bodyMedium,
                )
            } else {
                TackleImage(image, null, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            }
        }
        Column(Modifier.weight(1f)) {
            Text(
                name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Text("@${account.acct}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        trailing()
    }
}

internal fun String.initial(): String {
    val first = firstOrNull() ?: return ""
    return if (first.isHighSurrogate() && getOrNull(1)?.isLowSurrogate() == true) take(2) else first.uppercase()
}

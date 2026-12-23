package com.sedsoftware.tackle.compose.ui.discover

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.sedsoftware.tackle.compose.designsystem.control.ButtonPriority
import com.sedsoftware.tackle.compose.designsystem.control.MessageAction
import com.sedsoftware.tackle.compose.designsystem.control.MulberryButton
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasGlyph
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasIcon
import com.sedsoftware.tackle.compose.designsystem.state.MulberryEmpty
import com.sedsoftware.tackle.compose.designsystem.state.MulberryFailure
import com.sedsoftware.tackle.compose.designsystem.state.MulberryLoading
import com.sedsoftware.tackle.compose.designsystem.state.MulberryPageFailure
import com.sedsoftware.tackle.compose.designsystem.state.StatePlacement
import com.sedsoftware.tackle.compose.ui.reactions.AccountRow
import com.sedsoftware.tackle.compose.ui.reactions.PreserveRowOffset
import com.sedsoftware.tackle.discover.discovery.DiscoveryComponent
import com.sedsoftware.tackle.discover.discovery.DiscoveryComponent.Feedback
import com.sedsoftware.tackle.discover.discovery.DiscoveryComponent.Model
import com.sedsoftware.tackle.discover.discovery.DiscoveryComponent.Section
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.common_retry
import tackle.shared.compose.generated.resources.discovery_directory
import tackle.shared.compose.generated.resources.discovery_empty
import tackle.shared.compose.generated.resources.discovery_hide
import tackle.shared.compose.generated.resources.discovery_load_error
import tackle.shared.compose.generated.resources.discovery_save_error
import tackle.shared.compose.generated.resources.discovery_suggestions
import tackle.shared.compose.generated.resources.explore_loading
import tackle.shared.compose.generated.resources.explore_unsupported
import tackle.shared.compose.generated.resources.reactions_load_more

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun PeopleList(component: DiscoveryComponent, model: Model) {
    val suggestions = model.section == Section.Suggestions
    val title = stringResource(if (suggestions) Res.string.discovery_suggestions else Res.string.discovery_directory)
    val retry = MessageAction(stringResource(Res.string.common_retry), component::onRetry)
    val loading = stringResource(Res.string.explore_loading)
    val state = rememberLazyListState()
    if (model.accounts.isEmpty()) {
        when {
            model.busy -> MulberryLoading(loading, StatePlacement.Embedded)
            model.feedback == Feedback.PEOPLE_UNAVAILABLE ->
                MulberryEmpty(title, stringResource(Res.string.explore_unsupported), StatePlacement.Embedded, icon = AtlasIcon.TAB_PROFILE)
            model.feedback != null ->
                MulberryFailure(title, stringResource(Res.string.discovery_load_error), retry, StatePlacement.Embedded)
            else -> MulberryEmpty(title, stringResource(Res.string.discovery_empty), StatePlacement.Embedded, icon = AtlasIcon.TAB_PROFILE)
        }
        return
    }
    // Read the saved origin once on re-entry. Never move focus as the profile opens.
    var origin by rememberSaveable { mutableStateOf<String?>(null) }
    var returning by remember { mutableStateOf(origin) }
    val reveal = if (returning == null || model.accounts.none { it.id == returning }) {
        LocalBringIntoViewSpec.current
    } else {
        PreserveRowOffset
    }
    Column {
        if (model.feedback == Feedback.SAVE_FAILED) {
            MulberryPageFailure(stringResource(Res.string.discovery_save_error), retry)
        }
        CompositionLocalProvider(LocalBringIntoViewSpec provides reveal) {
            LazyColumn(Modifier.fillMaxSize().testTag("people.list"), state = state) {
                items(model.accounts, key = { it.id }) { account ->
                    val focus = remember { FocusRequester() }
                    if (returning == account.id) LaunchedEffect(account.id) {
                        focus.requestFocus()
                        withFrameNanos { }
                        origin = null
                        returning = null
                    }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        AccountRow(account, Modifier.weight(1f).focusRequester(focus)) {
                            origin = account.id
                            component.onAccountClick(account.id)
                        }
                        if (suggestions) {
                            val hide = stringResource(Res.string.discovery_hide, account.acct)
                            IconButton(
                                onClick = { component.onDismissSuggestion(account.id) },
                                enabled = !model.busy,
                                modifier = Modifier.semantics { contentDescription = hide },
                            ) { AtlasGlyph(AtlasIcon.ATTACHMENT_CANCEL) }
                        }
                    }
                }
                item {
                    when {
                        model.busy -> MulberryLoading(loading, StatePlacement.Embedded)
                        model.feedback == Feedback.PEOPLE_UNAVAILABLE -> Text(stringResource(Res.string.explore_unsupported))
                        model.feedback == Feedback.LOAD_FAILED ->
                            MulberryPageFailure(stringResource(Res.string.discovery_load_error), retry)
                        !suggestions && model.hasMore -> MulberryButton(
                            stringResource(Res.string.reactions_load_more), component::onLoadMore, priority = ButtonPriority.Text,
                        )
                    }
                }
            }
        }
    }
}

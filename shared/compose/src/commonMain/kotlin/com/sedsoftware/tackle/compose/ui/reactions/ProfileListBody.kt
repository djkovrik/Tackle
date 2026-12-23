package com.sedsoftware.tackle.compose.ui.reactions

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.compose.designsystem.control.ButtonPriority
import com.sedsoftware.tackle.compose.designsystem.control.MulberryButton
import com.sedsoftware.tackle.root.AccountProfileComponent
import com.sedsoftware.tackle.root.AccountProfileComponent.Model
import com.sedsoftware.tackle.root.ProfileList
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.familiar_title
import tackle.shared.compose.generated.resources.profile_close
import tackle.shared.compose.generated.resources.profile_featured_tags

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ProfileListBody(component: AccountProfileComponent, model: Model, list: ProfileList, close: () -> Unit) {
    val familiar = list == ProfileList.FAMILIAR
    val title = if (familiar) Res.string.familiar_title else Res.string.profile_featured_tags
    val keys = if (familiar) model.familiarFollowers.map { it.id } else model.featuredTags
    val target = model.returnFocus
    val index = target?.key?.let { keys.indexOf(it) }?.coerceAtLeast(0) ?: 0
    val state = rememberLazyListState()
    var positioned by remember(target, index) { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    val closeFocus = remember { FocusRequester() }
    LaunchedEffect(model.listRevision) {
        if (target == null && model.profileList != null) closeFocus.requestFocus()
    }
    if (target != null && keys.isNotEmpty()) {
        LaunchedEffect(target, index) {
            state.scrollToItem(index, -target.offset)
            positioned = true
        }
    }
    Column(
        Modifier.fillMaxWidth().onPreviewKeyEvent {
            if (it.key == Key.Escape && it.type == KeyEventType.KeyDown) {
                close()
                true
            } else false
        }.padding(vertical = 12.dp),
    ) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(title), Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.titleMedium)
            MulberryButton(
                stringResource(Res.string.profile_close), close, Modifier.testTag("profile.list.close").focusRequester(closeFocus),
                priority = ButtonPriority.Text,
            )
        }
        val reveal = if (target != null) PreserveRowOffset else LocalBringIntoViewSpec.current
        CompositionLocalProvider(LocalBringIntoViewSpec provides reveal) {
            LazyColumn(Modifier.fillMaxWidth().testTag("profile.list"), state = state) {
                items(keys.size, key = { if (familiar) keys[it] else it }) { row ->
                    val restoring = positioned && index == row && target != null
                    val modifier = if (restoring) Modifier.focusRequester(focus) else Modifier
                    if (restoring) {
                        LaunchedEffect(target, row) {
                            withFrameNanos { }
                            focus.requestFocus(FocusDirection.Enter)
                            withFrameNanos { }
                            withFrameNanos { }
                            state.scrollToItem(index, -target.offset)
                            component.onProfileFocusRestored(model)
                        }
                    }
                    fun offset() = state.layoutInfo.visibleItemsInfo.firstOrNull { it.index == row }?.offset ?: 0
                    if (familiar) {
                        AccountRow(model.familiarFollowers[row], modifier) { component.onFamiliarClick(keys[row], model, offset()) }
                    } else {
                        val tag = keys[row]
                        val description = tagDescription(model, tag)
                        Text(
                            "#$tag",
                            modifier.fillMaxWidth().testTag("profile.list.tag.$row").semantics { contentDescription = description }
                                .profileLink { component.onFeaturedTagClick(tag, model, offset()) }
                                .heightIn(min = 48.dp).padding(horizontal = 16.dp, vertical = 12.dp),
                            color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleSmall,
                        )
                    }
                }
            }
        }
    }
}

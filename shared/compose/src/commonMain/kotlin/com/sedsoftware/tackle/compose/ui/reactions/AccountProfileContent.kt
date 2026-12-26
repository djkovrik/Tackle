package com.sedsoftware.tackle.compose.ui.reactions

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arkivanov.decompose.extensions.compose.subscribeAsState
import com.sedsoftware.tackle.compose.designsystem.control.ButtonPriority
import com.sedsoftware.tackle.compose.designsystem.control.ButtonSize
import com.sedsoftware.tackle.compose.designsystem.control.MenuCommand
import com.sedsoftware.tackle.compose.designsystem.control.MulberryButton
import com.sedsoftware.tackle.compose.designsystem.control.MulberryMenu
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasGlyph
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasIcon
import com.sedsoftware.tackle.compose.designsystem.icon.SparkIllustration
import com.sedsoftware.tackle.compose.designsystem.layout.TackleScreenLayout
import com.sedsoftware.tackle.compose.designsystem.theme.MulberryTheme
import com.sedsoftware.tackle.compose.designsystem.theme.TackleSpacing
import com.sedsoftware.tackle.compose.ui.CompositionLocalProviders.LocalPostMenuPresentation
import com.sedsoftware.tackle.domain.model.Account
import com.sedsoftware.tackle.root.DetailAction
import com.sedsoftware.tackle.root.DetailNotice
import com.sedsoftware.tackle.root.AccountProfileComponent
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.common_retry
import tackle.shared.compose.generated.resources.lists_title
import tackle.shared.compose.generated.resources.main_tab_profile
import tackle.shared.compose.generated.resources.moderation_account
import tackle.shared.compose.generated.resources.profile_collections
import tackle.shared.compose.generated.resources.profile_loading
import tackle.shared.compose.generated.resources.public_profile_actions
import tackle.shared.compose.generated.resources.public_profile_blocked
import tackle.shared.compose.generated.resources.public_profile_familiar_loading
import tackle.shared.compose.generated.resources.public_profile_familiar_retry
import tackle.shared.compose.generated.resources.public_profile_relationship_loading
import tackle.shared.compose.generated.resources.public_profile_relationship_retry
import tackle.shared.compose.generated.resources.reactions_profile_error
import tackle.shared.compose.generated.resources.social_familiar_error
import tackle.shared.compose.generated.resources.social_load_error
import tackle.shared.compose.generated.resources.social_note
import tackle.shared.compose.generated.resources.social_remove
import tackle.shared.compose.generated.resources.status_content_description_back

@Composable
internal fun AccountProfileContent(component: AccountProfileComponent) = MulberryTheme {
    val model = component.model.subscribeAsState().value
    if (model.followSettings != null) FollowSettingsDialog(component, model)
    if (model.detail != null) RelationshipDetails(component, model)
    model.profileList?.let { list ->
        val close = { component.onProfileList(null, model) }
        key(model.visit, model.listRevision) {
            ProfileFormWindow(close) { ProfileListBody(component, model, list, close) }
        }
    }
    TackleScreenLayout(topBar = { ProfileBar(component, model) }) {
        val account = model.account
        when {
            account != null && model.relationship?.blocking == true -> BlockedProfile(component, model, account)
            account != null -> ProfileBody(component, model, account)
            model.loading -> ProfileSkeleton()
            else -> key(model.visit, model.fullAttempt) {
                ProfileFailure(model.address) { component.onRetry(model) }
            }
        }
    }
}

@Composable
private fun ProfileBar(component: AccountProfileComponent, model: AccountProfileComponent.Model) {
    val back = stringResource(Res.string.status_content_description_back)
    Row(
        Modifier.fillMaxWidth().statusBarsPadding().heightIn(min = 56.dp).padding(end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = component::onBack, modifier = Modifier.semantics { contentDescription = back }) {
            AtlasGlyph(AtlasIcon.EDITOR_BACK)
        }
        Text(
            stringResource(Res.string.main_tab_profile), Modifier.weight(1f).semantics { heading() },
            style = MaterialTheme.typography.titleLarge,
        )
        val commands = buildList<MenuCommand> {
            if (model.canOpenDetail) {
                add(MenuCommand(stringResource(Res.string.social_note), AtlasIcon.VISIBILITY_PRIVATE) {
                    component.onDetail(DetailAction.OPEN_NOTE, model)
                })
            }
            if (model.canOpenCollections) {
                val label = stringResource(Res.string.profile_collections)
                add(MenuCommand(label, AtlasIcon.STATUS_BOOKMARK, onClick = component::onCollectionsClick))
            }
            if (model.canOpenLists) {
                add(MenuCommand(stringResource(Res.string.lists_title), AtlasIcon.HOME_LISTS, onClick = component::onListsClick))
            }
            if (model.canModerate && !model.relationshipBusy) {
                val label = stringResource(Res.string.moderation_account)
                add(MenuCommand(label, AtlasIcon.VISIBILITY_PRIVATE, onClick = component::onSafetyClick))
            }
            if (model.canRemoveFollower) {
                add(MenuCommand(stringResource(Res.string.social_remove), AtlasIcon.LIST_REMOVE, destructive = true) {
                    component.onDetail(DetailAction.REMOVE_FOLLOWER, model)
                })
            }
        }
        val trigger = remember { FocusRequester() }
        var returnToRow by remember(component, model.visit) { mutableStateOf(false) }
        var restore by remember(component, model.visit) { mutableStateOf(false) }
        if (model.detail != null) {
            LaunchedEffect(Unit) {
                restore = true
                returnToRow = model.detail?.fromRow == true
            }
        } else if (restore && commands.isNotEmpty()) {
            LaunchedEffect(Unit) {
                if (model.notice == DetailNotice.DELETED || !returnToRow || !model.canOpenDetail) trigger.requestFocus()
                restore = false
            }
        }
        key(model.visit, model.relationshipAttempt) {
            MulberryMenu(
                stringResource(Res.string.public_profile_actions), listOf(commands),
                Modifier.focusRequester(trigger), LocalPostMenuPresentation.current,
            )
        }
    }
}

@Composable
private fun BlockedProfile(component: AccountProfileComponent, model: AccountProfileComponent.Model, account: Account) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(TackleSpacing.screenEdge),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
    ) {
        Text(account.handle(), Modifier.semantics { heading() }, textAlign = TextAlign.Center)
        Text(
            stringResource(Res.string.public_profile_blocked),
            Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center,
        )
        if (model.relationshipBusy || model.relationshipFailed) {
            key(model.visit, model.relationshipAttempt) {
                SocialState(model.relationshipBusy, familiar = false, retry = { component.onRetryRelationship(model) })
            }
        }
        if (model.canModerate) {
            MulberryButton(stringResource(Res.string.moderation_account), component::onSafetyClick, enabled = !model.relationshipBusy)
        }
    }
}

@Composable
private fun ProfileBody(component: AccountProfileComponent, model: AccountProfileComponent.Model, account: Account) {
    if (model.feed == null) {
        // Keep independent profile reads and retries available while the relationship is unknown.
        val scroll = rememberLazyListState()
        LazyColumn(Modifier.fillMaxSize().testTag("public.scroll"), state = scroll) {
            item { ProfileOverview(component, model, account, scroll) }
        }
        return
    }
    val holder = rememberSaveableStateHolder()
    holder.SaveableStateProvider(model.section.name) {
        ProfileFeed(component, model) { scroll -> ProfileOverview(component, model, account, scroll) }
    }
}

@Composable
@OptIn(ExperimentalFoundationApi::class)
private fun ProfileOverview(
    component: AccountProfileComponent,
    model: AccountProfileComponent.Model,
    account: Account,
    scroll: LazyListState,
) {
    val focus = remember(component) { FocusRequester() }
    val link = remember(component) { FocusRequester() }
    val target = model.returnFocus?.takeIf { model.profileList == null }
    if (target != null) {
        LaunchedEffect(target) {
            val offset = if (target.key == null) scroll.firstVisibleItemScrollOffset else target.offset
            withFrameNanos { }
            if (!link.requestFocus(FocusDirection.Enter)) {
                withFrameNanos { }
                link.requestFocus(FocusDirection.Enter)
            }
            withFrameNanos { }
            withFrameNanos { }
            scroll.scrollToItem(0, offset)
            component.onProfileFocusRestored(model)
        }
    }
    val returning = model.movedReturnPx
    if (returning != null) {
        LaunchedEffect(component, returning) {
            scroll.scrollToItem(0, returning)
            if (!focus.requestFocus(FocusDirection.Enter)) {
                withFrameNanos { }
                focus.requestFocus(FocusDirection.Enter)
            }
            withFrameNanos { }
            scroll.scrollToItem(0, returning)
            component.onMovedRestored()
        }
    }
    val reveal = if (returning != null || target != null) PreserveRowOffset else LocalBringIntoViewSpec.current
    CompositionLocalProvider(LocalBringIntoViewSpec provides reveal) {
        Column(Modifier.fillMaxWidth()) {
            ProfileIdentity(account, model.coverFailed, component::onCoverFailed, model.relationship?.followedBy == true) {
                FollowControl(component, model)
            }
            Column(
                Modifier.fillMaxWidth().padding(horizontal = TackleSpacing.screenEdge, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                model.destination?.let { target ->
                    MovedRow(target, Modifier.focusRequester(focus)) {
                        component.onMovedClick(scroll.firstVisibleItemScrollOffset, model.visit)
                    }
                }
                if ((model.relationshipBusy && model.relationship == null) || model.relationshipFailed) {
                    key(model.visit, model.relationshipAttempt) {
                        SocialState(model.relationshipBusy, familiar = false, retry = { component.onRetryRelationship(model) })
                    }
                }
                if (model.bio.isNotBlank()) Text(model.bio, style = MaterialTheme.typography.bodyLarge)
                account.fields.forEach { field -> PublicProfileField(field) }
                if (model.featuredTags.isNotEmpty()) key(model.visit, model.listRevision) {
                    ProfileFeaturedTags(component, model, link) { scroll.firstVisibleItemScrollOffset }
                }
                ProfileCounts(account) { component.onSectionClick(it, model) }
                if ((model.familiarBusy && model.familiarFollowers.isEmpty()) || model.familiarFailed) {
                    key(model.visit, model.familiarAttempt) {
                        SocialState(model.familiarBusy, familiar = true, retry = { component.onRetryFamiliar(model) })
                    }
                }
                if (model.familiarFollowers.isNotEmpty()) key(model.visit, model.listRevision) {
                    FamiliarSummary(component, model, link) { scroll.firstVisibleItemScrollOffset }
                }
                RelationshipActions(component, model)
            }
        }
    }
}

@Composable
private fun ProfileFailure(address: String, retry: () -> Unit) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
    ) {
        SparkIllustration()
        Text(
            stringResource(Res.string.reactions_profile_error),
            Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center,
        )
        if (address.isNotBlank()) Text("@${address.removePrefix("@")}", textAlign = TextAlign.Center)
        MulberryButton(stringResource(Res.string.common_retry), retry, Modifier.testTag("public.retry"))
    }
}

@Composable
@OptIn(ExperimentalLayoutApi::class)
internal fun SocialState(busy: Boolean, familiar: Boolean, retry: () -> Unit) {
    val loading = if (familiar) Res.string.public_profile_familiar_loading else Res.string.public_profile_relationship_loading
    val failure = if (familiar) Res.string.social_familiar_error else Res.string.social_load_error
    val action = if (familiar) Res.string.public_profile_familiar_retry else Res.string.public_profile_relationship_retry
    val label = stringResource(action)
    val tag = if (familiar) "public.familiar" else "public.relationship"
    Column {
        HorizontalDivider()
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val narrow = maxWidth < with(LocalDensity.current) { 300.sp.toDp() }
            FlowRow(
                Modifier.fillMaxWidth().heightIn(min = 48.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                maxItemsInEachRow = if (narrow) 1 else 2,
            ) {
                Text(
                    stringResource(if (busy) loading else failure),
                    Modifier.weight(1f).padding(vertical = 12.dp).semantics { liveRegion = LiveRegionMode.Polite },
                    color = if (busy) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                )
                if (!busy) MulberryButton(
                    stringResource(Res.string.common_retry), retry,
                    Modifier.testTag(tag).semantics { contentDescription = label },
                    size = ButtonSize.Compact, priority = ButtonPriority.Text,
                )
            }
        }
        HorizontalDivider()
    }
}

@Composable
private fun ProfileSkeleton() {
    val loading = stringResource(Res.string.profile_loading)
    val color = MaterialTheme.colorScheme.secondaryContainer
    val shape = MaterialTheme.shapes.medium
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).clearAndSetSemantics {
        contentDescription = loading
        progressBarRangeInfo = ProgressBarRangeInfo.Indeterminate
    }) {
        Box(Modifier.fillMaxWidth().height(96.dp).background(MaterialTheme.colorScheme.secondaryContainer))
        Column(Modifier.padding(horizontal = TackleSpacing.screenEdge), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Box(Modifier.offset(y = (-24).dp).size(72.dp).clip(CircleShape).background(color, shape))
                Box(Modifier.padding(top = 12.dp).width(108.dp).height(40.dp).background(color, shape))
            }
            Box(Modifier.width(152.dp).height(14.dp).background(color, shape))
            Box(Modifier.width(196.dp).height(14.dp).background(color, shape))
            Box(Modifier.padding(top = 10.dp).fillMaxWidth().height(14.dp).background(color, shape))
            Box(Modifier.width(196.dp).height(14.dp).background(color, shape))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceAround) {
                repeat(PROFILE_COUNT_SLOTS) {
                    Box(Modifier.width(64.dp).height(36.dp).background(color, shape))
                }
            }
        }
    }
}

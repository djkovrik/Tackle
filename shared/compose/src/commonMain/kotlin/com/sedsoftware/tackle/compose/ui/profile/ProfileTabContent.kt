package com.sedsoftware.tackle.compose.ui.profile

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.arkivanov.decompose.extensions.compose.subscribeAsState
import com.sedsoftware.tackle.compose.core.BackHandler
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasGlyph
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasIcon
import com.sedsoftware.tackle.compose.designsystem.theme.MulberryTheme
import com.sedsoftware.tackle.compose.designsystem.theme.TackleShapes
import com.sedsoftware.tackle.compose.designsystem.theme.TackleSpacing
import com.sedsoftware.tackle.compose.designsystem.theme.tabIndicator
import com.sedsoftware.tackle.compose.designsystem.theme.tackleActionSize
import com.sedsoftware.tackle.compose.ui.notifications.FollowRequestsContent
import com.sedsoftware.tackle.notifications.ProfileFollowRequestsComponent
import com.sedsoftware.tackle.profile.ProfileTabComponent
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.filters_title
import tackle.shared.compose.generated.resources.main_tab_profile
import tackle.shared.compose.generated.resources.moderation_title
import tackle.shared.compose.generated.resources.preferences_title
import tackle.shared.compose.generated.resources.profile_about_group
import tackle.shared.compose.generated.resources.profile_collections
import tackle.shared.compose.generated.resources.profile_edit_tab
import tackle.shared.compose.generated.resources.profile_endorsements
import tackle.shared.compose.generated.resources.profile_featured_tags
import tackle.shared.compose.generated.resources.profile_followed_tags
import tackle.shared.compose.generated.resources.profile_logout
import tackle.shared.compose.generated.resources.profile_logout_title
import tackle.shared.compose.generated.resources.profile_lookup
import tackle.shared.compose.generated.resources.profile_my
import tackle.shared.compose.generated.resources.profile_privacy_group
import tackle.shared.compose.generated.resources.profile_search_group
import tackle.shared.compose.generated.resources.requests_title
import tackle.shared.compose.generated.resources.search_back

@Composable
internal fun ProfileTabContent(
    component: ProfileTabComponent,
    modifier: Modifier = Modifier,
    requests: ProfileFollowRequestsComponent? = null,
) {
    val valid by component.sessionValid.subscribeAsState()
    if (!valid) return
    val editor by component.editor.model.subscribeAsState()
    key(component) {
        val state = rememberSaveableStateHolder()
        if (editor.open) {
            ProfileEditorContent(component.editor, editor, modifier)
        } else if (requests != null && requests.open.subscribeAsState().value) {
            Column(modifier.fillMaxSize()) { FollowRequestsContent(requests) }
        } else {
            state.SaveableStateProvider("profile") {
                ProfileContent(component, modifier, openRequests = requests?.let { it::onOpen })
            }
        }
    }
}

internal enum class ProfilePage { Home, Lookup, Logout }

@Composable
internal fun ProfileContent(
    component: ProfileTabComponent,
    modifier: Modifier = Modifier,
    initialPage: ProfilePage = ProfilePage.Home,
    initialScroll: Int = 0,
    openRequests: (() -> Unit)? = null,
) {
    val source = rememberSaveable { mutableStateOf("") }
    val scroll = rememberScrollState(initialScroll)
    var lookup by rememberSaveable { mutableStateOf(initialPage == ProfilePage.Lookup) }
    var address by rememberSaveable { mutableStateOf("") }
    // A destructive confirmation must be opened again after leaving this tab.
    var confirming by remember { mutableStateOf(initialPage == ProfilePage.Logout) }
    val page = when {
        confirming -> ProfilePage.Logout
        lookup -> ProfilePage.Lookup
        else -> ProfilePage.Home
    }
    fun back() {
        confirming = false
        lookup = false
    }
    BackHandler(component.backHandler, page != ProfilePage.Home, ::back)
    MulberryTheme {
        Box(
            modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).statusBarsPadding().imePadding()
                .onPreviewKeyEvent {
                    if (page != ProfilePage.Home && it.key == Key.Escape && it.type == KeyEventType.KeyDown) {
                        back()
                        true
                    } else false
                },
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(Modifier.widthIn(max = 640.dp).fillMaxWidth()) {
                ProfileHeader(page, ::back)
                when (page) {
                    ProfilePage.Home -> ProfileMenu(
                        component, scroll, source.value, { source.value = it }, { lookup = true }, { confirming = true }, openRequests,
                    )
                    ProfilePage.Lookup -> ProfileLookup(component, address, { address = it }, { lookup })
                    ProfilePage.Logout -> ProfileLogout(component, ::back, { confirming })
                }
            }
        }
    }
}

@Composable
private fun ProfileHeader(page: ProfilePage, back: () -> Unit) {
    val title = when (page) {
        ProfilePage.Home -> Res.string.main_tab_profile
        ProfilePage.Lookup -> Res.string.profile_lookup
        ProfilePage.Logout -> Res.string.profile_logout_title
    }
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp)
            .padding(start = if (page == ProfilePage.Home) TackleSpacing.screenEdge else 4.dp, end = TackleSpacing.screenEdge),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (page != ProfilePage.Home) {
            val label = stringResource(Res.string.search_back)
            IconButton(back, Modifier.semantics { contentDescription = label }) { AtlasGlyph(AtlasIcon.EDITOR_BACK) }
        }
        Text(
            stringResource(title), Modifier.padding(vertical = 4.dp).semantics { heading() },
            style = MaterialTheme.typography.titleLarge,
        )
    }
}

@Composable
private fun ProfileMenu(
    component: ProfileTabComponent,
    scroll: ScrollState,
    source: String,
    select: (String) -> Unit,
    lookup: () -> Unit,
    logout: () -> Unit,
    openRequests: (() -> Unit)?,
) {
    val collections by component.supportsCollections.subscribeAsState()
    var active by remember { mutableStateOf(true) }
    DisposableEffect(Unit) { onDispose { active = false } }
    val focus = remember { FocusRequester() }
    Column(Modifier.fillMaxWidth().verticalScroll(scroll)) {
        @Composable
        fun Item(id: String, label: StringResource, action: () -> Unit) {
            val target = if (source == id) Modifier.focusRequester(focus) else Modifier
            ProfileRow(id, stringResource(label), component.accountLabel, target) {
                if (active && component.canInteract()) {
                    select(id)
                    action()
                }
            }
        }
        Item("own", Res.string.profile_my, component::onProfileClick)
        HorizontalDivider()
        GroupTitle(Res.string.profile_about_group)
        Item("edit", Res.string.profile_edit_tab, component.editor::onOpen)
        Item("endorsements", Res.string.profile_endorsements, component::onEndorsementsClick)
        Item("featured", Res.string.profile_featured_tags, component::onFeaturedTagsClick)
        GroupTitle(Res.string.profile_search_group)
        Item("followed", Res.string.profile_followed_tags, component::onFollowedTagsClick)
        if (collections) Item("collections", Res.string.profile_collections, component::onCollectionsClick)
        Item("lookup", Res.string.profile_lookup, lookup)
        GroupTitle(Res.string.profile_privacy_group)
        FollowApproval(component)
        if (openRequests != null) Item("followRequests", Res.string.requests_title, openRequests)
        Item("filters", Res.string.filters_title, component::onFiltersClick)
        Item("moderation", Res.string.moderation_title, component::onModerationClick)
        HorizontalDivider(Modifier.padding(horizontal = TackleSpacing.screenEdge, vertical = 6.dp))
        Item("settings", Res.string.preferences_title, component::onPreferencesClick)
        Item("logout", Res.string.profile_logout, logout)
    }
    LaunchedEffect(Unit) {
        if (source.isNotEmpty() && (source != "collections" || collections)) focus.requestFocus()
    }
}

@Composable
private fun GroupTitle(title: StringResource) {
    Text(
        stringResource(title),
        Modifier.padding(horizontal = TackleSpacing.screenEdge).padding(top = 16.dp, bottom = 2.dp).semantics { heading() },
        color = MaterialTheme.colorScheme.primary,
        style = MaterialTheme.typography.labelLarge,
    )
}

@Composable
private fun ProfileRow(id: String, label: String, account: String, modifier: Modifier = Modifier, click: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val own = id == "own"
    val destructive = id == "logout"
    val interactions = remember { MutableInteractionSource() }
    val focused by interactions.collectIsFocusedAsState()
    val ring = if (focused) Modifier.border(2.dp, colors.primary, TackleShapes.control) else Modifier
    Row(
        modifier.fillMaxWidth().testTag("profile.$id").then(ring)
            .clickable(interactionSource = interactions, indication = LocalIndication.current, role = Role.Button, onClick = click)
            .tackleActionSize().padding(horizontal = TackleSpacing.screenEdge, vertical = if (own) 12.dp else 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (own) {
            Box(
                Modifier.size(44.dp).background(colors.tabIndicator, TackleShapes.avatar).clearAndSetSemantics {},
                contentAlignment = Alignment.Center,
            ) {
                Text(account.removePrefix("@").take(1).uppercase(), color = colors.primary, style = MaterialTheme.typography.titleMedium)
            }
            Column(Modifier.weight(1f)) {
                Text(account, style = MaterialTheme.typography.titleMedium)
                Text(label, color = colors.primary, style = MaterialTheme.typography.bodyMedium)
            }
        } else {
            Text(
                label, Modifier.weight(1f), color = if (destructive) colors.error else colors.onSurface,
                style = MaterialTheme.typography.bodyLarge,
            )
        }
        if (!destructive) AtlasGlyph(AtlasIcon.MATERIAL_KEYBOARD_ARROW_RIGHT, Modifier.size(18.dp), colors.onSurfaceVariant)
    }
}

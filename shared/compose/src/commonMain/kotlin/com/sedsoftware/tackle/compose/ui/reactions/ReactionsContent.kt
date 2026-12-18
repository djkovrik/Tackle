package com.sedsoftware.tackle.compose.ui.reactions

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.arkivanov.decompose.extensions.compose.subscribeAsState
import com.sedsoftware.tackle.compose.TackleScreenTemplate
import com.sedsoftware.tackle.compose.widget.TackleButton
import com.sedsoftware.tackle.compose.widget.TackleImage
import com.sedsoftware.tackle.domain.model.Account
import com.sedsoftware.tackle.domain.model.type.ProfileSection
import com.sedsoftware.tackle.root.AccountProfileComponent
import com.sedsoftware.tackle.root.ReactionsComponent
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.resources.StringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.lists_title
import tackle.shared.compose.generated.resources.common_retry
import tackle.shared.compose.generated.resources.editor_back
import tackle.shared.compose.generated.resources.main_tab_profile
import tackle.shared.compose.generated.resources.moderation_account
import tackle.shared.compose.generated.resources.profile_collections
import tackle.shared.compose.generated.resources.profile_featured_tags
import tackle.shared.compose.generated.resources.profile_moved
import tackle.shared.compose.generated.resources.profile_new
import tackle.shared.compose.generated.resources.profile_replies
import tackle.shared.compose.generated.resources.profile_media
import tackle.shared.compose.generated.resources.profile_pinned
import tackle.shared.compose.generated.resources.reactions_boosts
import tackle.shared.compose.generated.resources.reactions_empty
import tackle.shared.compose.generated.resources.reactions_error
import tackle.shared.compose.generated.resources.reactions_favourites
import tackle.shared.compose.generated.resources.reactions_followers
import tackle.shared.compose.generated.resources.profile_endorsements
import tackle.shared.compose.generated.resources.profile_address
import tackle.shared.compose.generated.resources.profile_endorsements_empty
import tackle.shared.compose.generated.resources.reactions_following
import tackle.shared.compose.generated.resources.reactions_load_more
import tackle.shared.compose.generated.resources.reactions_posts
import tackle.shared.compose.generated.resources.reactions_profile_error
import tackle.shared.compose.generated.resources.status_content_description_back

@Composable
internal fun ReactionsContent(component: ReactionsComponent) {
    val model by component.model.subscribeAsState()
    val endorsements = model.section == ProfileSection.ENDORSEMENTS
    val state = rememberLazyListState()
    val draft = rememberFeatureDraft(model.successCount)
    LaunchedEffect(model.changeFailed) {
        if (model.changeFailed) state.scrollToItem(0)
    }
    TackleScreenTemplate(
        titleResource = model.section?.title() ?: if (model.reblogs) Res.string.reactions_boosts else Res.string.reactions_favourites,
        navigationIcon = Res.drawable.editor_back,
        navigationDescription = stringResource(Res.string.status_content_description_back),
        onNavigationClick = component::onBack,
    ) {
        LazyColumn(
            state = state,
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = if (model.accounts.isEmpty() && !endorsements) Arrangement.Center else Arrangement.Top,
        ) {
            if (endorsements) item {
                FeatureInput(
                    draft = draft,
                    label = Res.string.profile_address,
                    enabled = model.canChange,
                    valid = draft.text.trim().removePrefix("@").isNotBlank(),
                    busy = model.busy,
                    failed = model.changeFailed,
                    add = {
                        draft.markAction(model.successCount)
                        component.onAdd(it)
                    },
                    retry = component::onRetryChange,
                )
            }
            items(model.accounts, key = { it.id }) { account ->
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Identity(
                        account = account,
                        modifier = Modifier.weight(1f)
                            .clickable(role = Role.Button) { component.onAccountClick(account.id) }
                            .padding(start = 20.dp, end = if (endorsements) 4.dp else 20.dp, top = 12.dp, bottom = 12.dp),
                    )
                    if (endorsements) {
                        RemoveFeature("@${account.acct}", model.canChange) {
                            draft.markAction()
                            component.onRemove(account.id)
                        }
                    }
                }
            }
            item {
                when {
                    model.loading -> CircularProgressIndicator(Modifier.padding(16.dp))
                    model.failed -> Retry(stringResource(Res.string.reactions_error), component::onRetry)
                    model.hasMore -> TextButton(onClick = component::onLoadMore, enabled = !model.busy) {
                        Text(stringResource(Res.string.reactions_load_more))
                    }
                    model.accounts.isEmpty() && model.section == ProfileSection.ENDORSEMENTS -> Text(
                        text = stringResource(Res.string.profile_endorsements_empty),
                        modifier = Modifier.padding(20.dp),
                        textAlign = TextAlign.Center,
                    )
                    model.accounts.isEmpty() -> Text(stringResource(Res.string.reactions_empty))
                }
            }
        }
    }
}

@Composable
internal fun AccountProfileContent(component: AccountProfileComponent) {
    val model by component.model.subscribeAsState()
    TackleScreenTemplate(
        titleResource = Res.string.main_tab_profile,
        actions = {
            if (model.canModerate) {
                TextButton(onClick = component::onSafetyClick, enabled = !model.relationshipBusy) {
                    Text(stringResource(Res.string.moderation_account))
                }
            }
        },
        navigationIcon = Res.drawable.editor_back,
        navigationDescription = stringResource(Res.string.status_content_description_back),
        onNavigationClick = component::onBack,
    ) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            val account = model.account
            when {
                model.loading || model.failed || account == null -> Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.verticalScroll(rememberScrollState()).padding(20.dp),
                ) {
                    if (model.address.isNotBlank()) Text("@${model.address.removePrefix("@")}")
                    if (model.loading) CircularProgressIndicator()
                    else Retry(stringResource(Res.string.reactions_profile_error), component::onRetry)
                }
                else -> Column(
                    modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(20.dp),
                ) {
                    Identity(account, expanded = true)
                    if (model.canOpenCollections) {
                        TextButton(onClick = component::onCollectionsClick) {
                            Text(stringResource(Res.string.profile_collections))
                        }
                    }
                    if (model.canModerate) {
                        TextButton(onClick = component::onListsClick, enabled = model.canOpenLists) {
                            Text(stringResource(Res.string.lists_title))
                        }
                    }
                    RelationshipActions(component, model, account)
                    account.moved?.takeIf { it.id.isNotBlank() && it.id != account.id }?.let { target ->
                        Column(
                            modifier = Modifier.fillMaxWidth()
                                .background(MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.shapes.medium)
                                .padding(16.dp),
                        ) {
                            Text(
                                text = stringResource(Res.string.profile_moved, target.acct),
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                            )
                            TextButton(onClick = component::onMovedClick) { Text(stringResource(Res.string.profile_new)) }
                        }
                    }
                    if (model.bio.isNotBlank()) Text(model.bio, style = MaterialTheme.typography.bodyLarge)
                    if (model.featuredTags.isNotEmpty()) {
                        ProfileFeaturedTags(model.featuredTags, component::onFeaturedTagClick)
                    }
                    HorizontalDivider()
                    ProfileSections(account, component::onSectionClick)
                }
            }
        }
    }
}

@Composable
internal fun Identity(account: Account, modifier: Modifier = Modifier, expanded: Boolean = false) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val name = account.displayName.ifBlank { account.username }
        Box(
            modifier = Modifier.size(if (expanded) 72.dp else 48.dp)
                .clip(CircleShape).background(MaterialTheme.colorScheme.secondaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            if (account.avatarStatic.isBlank()) {
                Text(name.take(1).uppercase(), color = MaterialTheme.colorScheme.onSecondaryContainer)
            } else {
                TackleImage(
                    imageUrl = account.avatarStatic,
                    imageParams = null,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = name,
                style = if (expanded) MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleMedium,
                maxLines = if (expanded) Int.MAX_VALUE else 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "@${account.acct}",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = if (expanded) Int.MAX_VALUE else 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ProfileFeaturedTags(tags: List<String>, open: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(Res.string.profile_featured_tags), style = MaterialTheme.typography.titleSmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            tags.forEach { tag ->
                SuggestionChip(onClick = { open(tag) }, label = { Text("#$tag") })
            }
        }
    }
}

@Composable
private fun ProfileSections(account: Account, open: (ProfileSection) -> Unit) {
    Column {
        ProfileSection.entries.forEach { section ->
            if (section == ProfileSection.ENDORSEMENTS) return@forEach
            if (section == ProfileSection.FOLLOWING) HorizontalDivider()
            val count = when (section) {
                ProfileSection.POSTS -> account.statusesCount
                ProfileSection.FOLLOWERS -> account.followersCount
                ProfileSection.FOLLOWING -> account.followingCount
                else -> null
            }
            Row(
                modifier = Modifier.fillMaxWidth().clickable(role = Role.Button) { open(section) }
                    .heightIn(min = 56.dp).padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(stringResource(section.title()), modifier = Modifier.weight(1f), color = MaterialTheme.colorScheme.primary)
                if (count != null) Text(count.toString(), style = MaterialTheme.typography.titleMedium)
                Text("›", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

internal fun ProfileSection.title(): StringResource = when (this) {
    ProfileSection.POSTS -> Res.string.reactions_posts
    ProfileSection.REPLIES -> Res.string.profile_replies
    ProfileSection.MEDIA -> Res.string.profile_media
    ProfileSection.PINNED -> Res.string.profile_pinned
    ProfileSection.FOLLOWING -> Res.string.reactions_following
    ProfileSection.FOLLOWERS -> Res.string.reactions_followers
    ProfileSection.ENDORSEMENTS -> Res.string.profile_endorsements
}

@Composable
internal fun Retry(message: String, onRetry: () -> Unit, enabled: Boolean = true) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.padding(20.dp),
    ) {
        Text(message)
        TackleButton(text = stringResource(Res.string.common_retry), onClick = onRetry, enabled = enabled)
    }
}

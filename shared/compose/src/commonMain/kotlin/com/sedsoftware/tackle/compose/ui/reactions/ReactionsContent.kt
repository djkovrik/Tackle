package com.sedsoftware.tackle.compose.ui.reactions

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.arkivanov.decompose.extensions.compose.subscribeAsState
import com.sedsoftware.tackle.compose.TackleScreenTemplate
import com.sedsoftware.tackle.compose.widget.TackleButton
import com.sedsoftware.tackle.compose.widget.TackleImage
import com.sedsoftware.tackle.domain.model.Account
import com.sedsoftware.tackle.root.AccountProfileComponent
import com.sedsoftware.tackle.root.ReactionsComponent
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.common_retry
import tackle.shared.compose.generated.resources.editor_back
import tackle.shared.compose.generated.resources.main_tab_profile
import tackle.shared.compose.generated.resources.reactions_boosts
import tackle.shared.compose.generated.resources.reactions_empty
import tackle.shared.compose.generated.resources.reactions_error
import tackle.shared.compose.generated.resources.reactions_favourites
import tackle.shared.compose.generated.resources.reactions_followers
import tackle.shared.compose.generated.resources.reactions_following
import tackle.shared.compose.generated.resources.reactions_load_more
import tackle.shared.compose.generated.resources.reactions_posts
import tackle.shared.compose.generated.resources.reactions_profile_error
import tackle.shared.compose.generated.resources.status_content_description_back

@Composable
internal fun ReactionsContent(component: ReactionsComponent) {
    val model by component.model.subscribeAsState()
    TackleScreenTemplate(
        titleResource = if (model.reblogs) Res.string.reactions_boosts else Res.string.reactions_favourites,
        navigationIcon = Res.drawable.editor_back,
        navigationDescription = stringResource(Res.string.status_content_description_back),
        onNavigationClick = component::onBack,
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = if (model.accounts.isEmpty()) Arrangement.Center else Arrangement.Top,
        ) {
            items(model.accounts, key = { it.id }) { account ->
                Identity(
                    account = account,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(role = Role.Button) { component.onAccountClick(account.id) }
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                )
            }
            item {
                when {
                    model.loading -> CircularProgressIndicator(Modifier.padding(16.dp))
                    model.failed -> Retry(stringResource(Res.string.reactions_error), component::onRetry)
                    model.hasMore -> TextButton(onClick = component::onLoadMore) {
                        Text(stringResource(Res.string.reactions_load_more))
                    }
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
        navigationIcon = Res.drawable.editor_back,
        navigationDescription = stringResource(Res.string.status_content_description_back),
        onNavigationClick = component::onBack,
    ) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            val account = model.account
            when {
                model.loading -> CircularProgressIndicator()
                model.failed || account == null -> Retry(stringResource(Res.string.reactions_profile_error), component::onRetry)
                else -> Column(
                    modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(20.dp),
                ) {
                    Identity(account, expanded = true)
                    if (model.bio.isNotBlank()) Text(model.bio, style = MaterialTheme.typography.bodyLarge)
                    HorizontalDivider()
                    Count(stringResource(Res.string.reactions_posts), account.statusesCount)
                    Count(stringResource(Res.string.reactions_followers), account.followersCount)
                    Count(stringResource(Res.string.reactions_following), account.followingCount)
                }
            }
        }
    }
}

@Composable
private fun Identity(account: Account, modifier: Modifier = Modifier, expanded: Boolean = false) {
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

@Composable
private fun Count(label: String, count: Long) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(label, modifier = Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(count.toString(), style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
private fun Retry(message: String, onRetry: () -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.padding(20.dp),
    ) {
        Text(message)
        TackleButton(text = stringResource(Res.string.common_retry), onClick = onRetry)
    }
}

package com.sedsoftware.tackle.compose.ui.reactions

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.arkivanov.decompose.extensions.compose.subscribeAsState
import com.sedsoftware.tackle.compose.designsystem.control.MulberryButton
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasGlyph
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasIcon
import com.sedsoftware.tackle.compose.designsystem.layout.TackleScreenLayout
import com.sedsoftware.tackle.compose.designsystem.theme.MulberryTheme
import com.sedsoftware.tackle.compose.widget.TackleImage
import com.sedsoftware.tackle.domain.model.Account
import com.sedsoftware.tackle.domain.model.type.ProfileSection
import com.sedsoftware.tackle.root.ReactionsComponent
import com.sedsoftware.tackle.root.ReactionsComponent.Model
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.common_retry
import tackle.shared.compose.generated.resources.feature_expired
import tackle.shared.compose.generated.resources.feature_unrecommend
import tackle.shared.compose.generated.resources.profile_address
import tackle.shared.compose.generated.resources.profile_endorsements
import tackle.shared.compose.generated.resources.profile_endorsements_empty
import tackle.shared.compose.generated.resources.profile_media
import tackle.shared.compose.generated.resources.profile_pinned
import tackle.shared.compose.generated.resources.profile_replies
import tackle.shared.compose.generated.resources.reactions_followers
import tackle.shared.compose.generated.resources.reactions_following
import tackle.shared.compose.generated.resources.reactions_posts

@Composable
internal fun ReactionsContent(component: ReactionsComponent) {
    val model by component.model.subscribeAsState()
    if (model.section == ProfileSection.ENDORSEMENTS) {
        Endorsements(component, model)
    } else {
        ReactionAccounts(component, model)
    }
}

@Composable
private fun Endorsements(component: ReactionsComponent, model: Model) = MulberryTheme {
    TackleScreenLayout(
        modifier = Modifier.imePadding().featureBack(component::onBack),
        topBar = { ReactionBar(Res.string.profile_endorsements, component::onBack, enabled = !model.busy) },
    ) {
        if (model.expired) {
            Text(stringResource(Res.string.feature_expired), Modifier.padding(16.dp))
        } else {
            EndorsementList(component, model)
        }
    }
}

@Composable
private fun EndorsementList(component: ReactionsComponent, model: Model) {
    val draft = remember { FeatureDraft() }
    val state = rememberLazyListState()
    var previous by remember { mutableStateOf(model) }
    LaunchedEffect(model) {
        val before = previous
        previous = model
        draft.focusRetry = model.changeFailed && before.failureCount != model.failureCount
        if (before.removalId != null && model.removalId == null) {
            val index = before.accounts.indexOfFirst { it.id == before.removalId }.coerceAtMost(model.accounts.lastIndex)
            draft.focusId = model.accounts.getOrNull(index)?.id
            draft.focusEditor = draft.focusId == null
            if (index >= 0 && state.layoutInfo.visibleItemsInfo.none { it.key == draft.focusId }) state.scrollToItem(index + 1)
        } else if (model.adding != before.adding) {
            draft.focusEditor = true
            state.scrollToItem(0)
        }
    }
    AccountList(
        component, model, state,
        header = { EndorsementInput(component, model, draft) },
        empty = Res.string.profile_endorsements_empty,
        remove = { account ->
            val label = stringResource(Res.string.feature_unrecommend, account.address(model.localDomain))
            val focus = rememberFeatureFocus(draft, account.id)
            IconButton(
                onClick = { component.onRemove(account.id, model) },
                enabled = model.canChange && model.failedAddition == null,
                modifier = Modifier.padding(end = 8.dp).focusRequester(focus).semantics { contentDescription = label },
            ) {
                AtlasGlyph(AtlasIcon.LIST_REMOVE)
            }
        },
    )
    model.accounts.firstOrNull { it.id == model.removalId }?.let { account ->
        FeatureRemovalDialog(
            FeatureRemoval(
                account.address(model.localDomain), false, model.busy, model.changeFailed, model.checking, model.failureCount,
            ),
            { component.onCancelRemove(model) },
        ) {
            if (model.changeFailed) component.onRetryChange(model) else component.onConfirmRemove(account.id, model)
        }
    }
}

private fun Account.address(domain: String): String =
    if ('@' in acct || domain.isBlank()) "@$acct" else "@$acct@$domain"

@Composable
private fun EndorsementInput(component: ReactionsComponent, model: Model, draft: FeatureDraft) {
    val text = model.draft
    val address = text.trim().removePrefix("@")
    val invalidDomain = address.startsWith('@') || address.endsWith('@') || address.count { it == '@' } > 1
    val invalid = address.isBlank() || address.any { it.isWhitespace() } || invalidDomain
    val failed = model.changeFailed && model.failedAddition != null
    FeatureInput(
        draft = draft,
        state = FeatureInputState(
            text = text,
            tag = false,
            adding = model.adding,
            enabled = model.canChange,
            busy = model.busy,
            submitting = model.busy && model.removalId == null,
            failureCount = model.failureCount,
            failed = failed,
            checking = model.checking,
            validation = if (invalid) Res.string.profile_address else null,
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
        MulberryButton(text = stringResource(Res.string.common_retry), onClick = onRetry, enabled = enabled)
    }
}

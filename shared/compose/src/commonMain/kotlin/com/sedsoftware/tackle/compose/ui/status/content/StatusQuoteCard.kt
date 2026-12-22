package com.sedsoftware.tackle.compose.ui.status.content

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.compose.designsystem.theme.TackleShapes
import com.sedsoftware.tackle.compose.designsystem.theme.TackleSpacing
import com.sedsoftware.tackle.compose.designsystem.theme.quoteDivider
import com.sedsoftware.tackle.compose.designsystem.theme.quoteSurface
import com.sedsoftware.tackle.compose.designsystem.theme.tackleActionSize
import com.sedsoftware.tackle.compose.ui.CompositionLocalProviders.LocalReadingPreferences
import com.sedsoftware.tackle.compose.widget.TackleImage
import com.sedsoftware.tackle.domain.model.Account
import com.sedsoftware.tackle.domain.model.QuoteState
import com.sedsoftware.tackle.domain.model.Status
import com.sedsoftware.tackle.domain.model.StatusQuote
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.quote_blocked_account
import tackle.shared.compose.generated.resources.quote_blocked_domain
import tackle.shared.compose.generated.resources.quote_deleted
import tackle.shared.compose.generated.resources.quote_muted
import tackle.shared.compose.generated.resources.quote_nested
import tackle.shared.compose.generated.resources.quote_open
import tackle.shared.compose.generated.resources.quote_pending
import tackle.shared.compose.generated.resources.quote_rejected
import tackle.shared.compose.generated.resources.quote_revoked
import tackle.shared.compose.generated.resources.quote_unauthorized
import tackle.shared.compose.generated.resources.quote_unavailable
import tackle.shared.compose.generated.resources.status_filtered_post

@Composable
internal fun StatusQuoteCard(quote: StatusQuote, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    val available = quote.openableId != null
    val openLabel = stringResource(Res.string.quote_open)
    val action = if (available) {
        Modifier.clickable(onClickLabel = openLabel, role = Role.Button, onClick = onOpen)
    } else {
        // Keep the reason separate from the enclosing post and consume taps without exposing an action.
        Modifier.semantics(mergeDescendants = true) {}.pointerInput(Unit) { detectTapGestures(onTap = {}) }
    }
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = modifier.padding(top = TackleSpacing.postBlock).fillMaxWidth()
            .clip(TackleShapes.quote).background(colors.quoteSurface)
            .drawBehind { drawRect(colors.quoteDivider, size = Size(TackleSpacing.step.toPx(), size.height)) }
            .then(action).tackleActionSize().padding(TackleSpacing.quoteInset),
        verticalArrangement = Arrangement.spacedBy(TackleSpacing.step, Alignment.CenterVertically),
    ) {
        val post = quote.quotedStatus
        when {
            !available -> Text(
                text = if (quote.state == QuoteState.ACCEPTED && !post?.filtered.isNullOrEmpty()) {
                    stringResource(Res.string.status_filtered_post)
                } else {
                    unavailableLabel(quote.state)
                },
                color = colors.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium,
            )
            post == null -> Text(openLabel, color = colors.primary, style = MaterialTheme.typography.bodyMedium)
            else -> QuoteContent(post, openLabel)
        }
    }
}

@Composable
private fun QuoteContent(post: Status, openLabel: String) {
    Column(verticalArrangement = Arrangement.spacedBy(TackleSpacing.step)) {
        QuoteAuthor(post.account)
        val expanded = post.spoilerText.isEmpty() || LocalReadingPreferences.current.expandSpoilers
        Text(
            text = if (expanded) post.contentAsPlainText.ifBlank { openLabel } else post.spoilerText,
            style = MaterialTheme.typography.bodyMedium,
            overflow = TextOverflow.Ellipsis,
            maxLines = 4,
        )
        if (expanded && post.quote != null) {
            Text(
                text = stringResource(Res.string.quote_nested),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun QuoteAuthor(account: Account) {
    Row(horizontalArrangement = Arrangement.spacedBy(TackleSpacing.postBlock)) {
        TackleImage(
            imageUrl = account.avatar,
            imageParams = null,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.size(24.dp).clip(TackleShapes.avatar),
        )
        val name = account.displayName.ifBlank { account.username }
        val handle = "@${account.acct}"
        val author = MaterialTheme.typography.titleMedium
        val metadata = MaterialTheme.typography.bodySmall
        val muted = MaterialTheme.colorScheme.onSurfaceVariant
        val measurer = rememberTextMeasurer()
        val gap = with(LocalDensity.current) { TackleSpacing.postBlock.roundToPx() }
        BoxWithConstraints(Modifier.weight(1f)) {
            val width = constraints.maxWidth
            val handleWidth = measurer.measure(handle, metadata).size.width
            val nameWidth = measurer.measure(name, author).size.width
            if (nameWidth + gap + handleWidth <= width) {
                Row(horizontalArrangement = Arrangement.spacedBy(TackleSpacing.postBlock)) {
                    Text(name, Modifier.alignByBaseline(), style = author, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(handle, Modifier.alignByBaseline(), style = metadata, color = muted)
                }
            } else {
                Column {
                    Text(name, style = author, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    val domain = handle.lastIndexOf('@')
                    val address = if (handleWidth > width && domain > 0) {
                        handle.substring(0, domain) + "\n" + handle.substring(domain)
                    } else {
                        handle
                    }
                    Text(address, style = metadata, color = muted)
                }
            }
        }
    }
}

@Composable
private fun unavailableLabel(state: QuoteState): String = stringResource(
    when (state) {
        QuoteState.PENDING -> Res.string.quote_pending
        QuoteState.REJECTED -> Res.string.quote_rejected
        QuoteState.REVOKED -> Res.string.quote_revoked
        QuoteState.DELETED -> Res.string.quote_deleted
        QuoteState.BLOCKED_ACCOUNT -> Res.string.quote_blocked_account
        QuoteState.BLOCKED_DOMAIN -> Res.string.quote_blocked_domain
        QuoteState.MUTED_ACCOUNT -> Res.string.quote_muted
        QuoteState.UNAUTHORIZED -> Res.string.quote_unauthorized
        QuoteState.ACCEPTED -> Res.string.quote_unavailable
    }
)

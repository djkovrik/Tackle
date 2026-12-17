package com.sedsoftware.tackle.compose.ui.status.content

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.compose.ui.CompositionLocalProviders.LocalReadingPreferences
import com.sedsoftware.tackle.domain.model.QuoteState
import com.sedsoftware.tackle.domain.model.StatusQuote
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.quote_blocked_account
import tackle.shared.compose.generated.resources.quote_blocked_domain
import tackle.shared.compose.generated.resources.quote_by
import tackle.shared.compose.generated.resources.quote_deleted
import tackle.shared.compose.generated.resources.quote_muted
import tackle.shared.compose.generated.resources.quote_nested
import tackle.shared.compose.generated.resources.quote_open
import tackle.shared.compose.generated.resources.quote_pending
import tackle.shared.compose.generated.resources.quote_rejected
import tackle.shared.compose.generated.resources.quote_revoked
import tackle.shared.compose.generated.resources.quote_unavailable

@Composable
internal fun StatusQuoteCard(quote: StatusQuote, onOpen: () -> Unit) {
    val available = quote.openableId != null
    val openLabel = stringResource(Res.string.quote_open)
    val action = if (available) {
        Modifier.clickable(onClickLabel = openLabel, role = Role.Button, onClick = onOpen)
    } else {
        Modifier
    }

    OutlinedCard(modifier = Modifier.padding(top = 12.dp).fillMaxWidth()) {
        Column(
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).then(action).padding(12.dp),
        ) {
            val post = quote.quotedStatus.takeIf { available }
            if (post != null) {
                Text(
                    text = stringResource(Res.string.quote_by, post.account.acct),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    overflow = TextOverflow.Ellipsis,
                    maxLines = 1,
                )
                val expanded = post.spoilerText.isEmpty() || LocalReadingPreferences.current.expandSpoilers
                Text(
                    text = if (expanded) post.contentAsPlainText.ifBlank { openLabel } else post.spoilerText,
                    style = MaterialTheme.typography.bodyMedium,
                    overflow = TextOverflow.Ellipsis,
                    maxLines = 4,
                    modifier = Modifier.padding(top = 4.dp),
                )
                if (post.quote != null && expanded) {
                    Text(
                        text = stringResource(Res.string.quote_nested),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                Text(
                    text = if (available) openLabel else unavailableLabel(quote.state),
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (available) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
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
        QuoteState.ACCEPTED, QuoteState.UNAUTHORIZED -> Res.string.quote_unavailable
    }
)

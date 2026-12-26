package com.sedsoftware.tackle.compose.ui.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasGlyph
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasIcon
import com.sedsoftware.tackle.compose.designsystem.theme.TackleShapes
import com.sedsoftware.tackle.compose.designsystem.theme.TackleSpacing
import com.sedsoftware.tackle.compose.designsystem.theme.quoteDivider
import com.sedsoftware.tackle.compose.designsystem.theme.quoteSurface
import com.sedsoftware.tackle.compose.ui.quotes.policyLabel
import com.sedsoftware.tackle.domain.model.type.StatusVisibility
import com.sedsoftware.tackle.editor.EditorComponent.Model
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.editor_approval
import tackle.shared.compose.generated.resources.editor_policy_summary
import tackle.shared.compose.generated.resources.editor_quote_label
import tackle.shared.compose.generated.resources.editor_quote_unsupported
import tackle.shared.compose.generated.resources.editor_reply_to
import tackle.shared.compose.generated.resources.inbox_address_hint
import tackle.shared.compose.generated.resources.inbox_ambiguous
import tackle.shared.compose.generated.resources.inbox_privacy
import tackle.shared.compose.generated.resources.inbox_recipients
import tackle.shared.compose.generated.resources.inbox_to
import tackle.shared.compose.generated.resources.menu_collapsed
import tackle.shared.compose.generated.resources.menu_expanded
import tackle.shared.compose.generated.resources.quote_unavailable

internal val Model.isInboxMessage: Boolean
    get() = replyVisibility == StatusVisibility.DIRECT && replyAuthor == null && quoteTarget == null

internal fun Model.hasContext(visibility: StatusVisibility): Boolean =
    replyAuthor != null || quoteTarget != null || visibility == StatusVisibility.DIRECT || policySelected && canSetPolicy(visibility)

@Composable
internal fun editorContextError(model: Model, visibility: StatusVisibility): String? = when {
    model.quoteTarget != null && !model.instanceInfoLoaded -> null
    model.quoteTarget != null && !model.quotesSupported -> stringResource(Res.string.editor_quote_unsupported)
    !model.quoteAvailable -> stringResource(Res.string.quote_unavailable)
    visibility == StatusVisibility.DIRECT && model.ambiguousRecipient -> stringResource(Res.string.inbox_ambiguous)
    visibility == StatusVisibility.DIRECT && !model.hasRecipient ->
        stringResource(if (model.isInboxMessage) Res.string.inbox_address_hint else Res.string.inbox_recipients)
    else -> null
}

@Composable
internal fun EditorContext(
    model: Model,
    visibility: StatusVisibility,
    error: String?,
    expanded: Boolean,
    toggle: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val text = MaterialTheme.typography
    Column(
        Modifier.fillMaxWidth().padding(horizontal = TackleSpacing.screenEdge).padding(top = TackleSpacing.postBlock),
        verticalArrangement = Arrangement.spacedBy(TackleSpacing.postBlock),
    ) {
        if (model.policySelected && model.canSetPolicy(visibility)) {
            val rule = stringResource(policyLabel(model.quoteApprovalPolicy, true)).lowercase()
            Text(stringResource(Res.string.editor_policy_summary, rule), style = text.bodySmall, color = colors.onSurfaceVariant)
        }
        model.replyAuthor?.let {
            val label = stringResource(Res.string.editor_reply_to, it.removePrefix("@"))
            Row(horizontalArrangement = Arrangement.spacedBy(TackleSpacing.postBlock)) {
                AtlasGlyph(AtlasIcon.STATUS_REPLY, tint = colors.primary)
                Text(
                    buildAnnotatedString {
                        append(label)
                        addStyle(SpanStyle(colors.onSurface, fontWeight = FontWeight.Medium), label.indexOf('@').coerceAtLeast(0), length)
                    },
                    style = text.bodyMedium,
                    color = colors.onSurfaceVariant,
                )
            }
        }
        model.quoteTarget?.takeIf { model.quoteAvailable }?.let { target ->
            Column(
                Modifier.fillMaxWidth().clip(TackleShapes.quote).background(colors.quoteSurface)
                    .drawBehind { drawRect(colors.quoteDivider, size = Size(3.dp.toPx(), size.height)) }
                    .semantics(mergeDescendants = true) {}
                    .padding(horizontal = TackleSpacing.quoteInset, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(TackleSpacing.step),
            ) {
                Text(stringResource(Res.string.editor_quote_label), style = text.bodyMedium, color = colors.onSurfaceVariant)
                Text("@" + target.acct.removePrefix("@"), style = text.bodyLarge, fontWeight = FontWeight.Medium)
                if (target.manual) Text(stringResource(Res.string.editor_approval), style = text.bodySmall, color = colors.primary)
            }
        }
        if (model.isInboxMessage) {
            Text(stringResource(Res.string.inbox_privacy), style = text.bodySmall, color = colors.onSurfaceVariant)
            if (model.hasRecipient) {
                RecipientSummary(model.recipients, expanded, toggle)
                if (error != null) Text(error, style = text.bodySmall, color = colors.error)
            } else {
                Text(stringResource(Res.string.inbox_address_hint), style = text.labelLarge, color = colors.primary)
            }
        } else if (error != null || visibility == StatusVisibility.DIRECT) {
            Text(
                error ?: stringResource(Res.string.inbox_recipients),
                style = text.bodySmall,
                color = if (error != null) colors.error else colors.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun RecipientSummary(addresses: List<String>, expanded: Boolean, toggle: () -> Unit) {
    val state = stringResource(if (expanded) Res.string.menu_expanded else Res.string.menu_collapsed)
    val accent = MaterialTheme.colorScheme.primary
    Row(
        Modifier.testTag("editor:recipients").semantics { stateDescription = state }
            .clickable(role = Role.Button, onClick = toggle).heightIn(min = 48.dp),
        horizontalArrangement = Arrangement.spacedBy(TackleSpacing.step),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            stringResource(Res.string.inbox_to, addresses.size),
            modifier = Modifier.weight(1f, fill = false),
            style = MaterialTheme.typography.labelLarge,
            color = accent,
        )
        AtlasGlyph(if (expanded) AtlasIcon.MATERIAL_EXPAND_LESS else AtlasIcon.MATERIAL_EXPAND_MORE, tint = accent)
    }
    if (expanded) {
        addresses.forEach { address ->
            Text(address, modifier = Modifier.fillMaxWidth(), style = MaterialTheme.typography.bodyMedium)
        }
    }
}

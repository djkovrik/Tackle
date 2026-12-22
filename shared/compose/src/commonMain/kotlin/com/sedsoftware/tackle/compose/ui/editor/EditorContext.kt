package com.sedsoftware.tackle.compose.ui.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.semantics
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
import tackle.shared.compose.generated.resources.inbox_recipients
import tackle.shared.compose.generated.resources.quote_unavailable

internal fun Model.hasContext(visibility: StatusVisibility): Boolean =
    replyAuthor != null || quoteTarget != null || visibility == StatusVisibility.DIRECT || policySelected && canSetPolicy(visibility)

@Composable
internal fun editorContextError(model: Model, visibility: StatusVisibility): String? = when {
    model.quoteTarget != null && !model.instanceInfoLoaded -> null
    model.quoteTarget != null && !model.quotesSupported -> stringResource(Res.string.editor_quote_unsupported)
    !model.quoteAvailable -> stringResource(Res.string.quote_unavailable)
    visibility == StatusVisibility.DIRECT && !model.hasRecipient -> stringResource(Res.string.inbox_recipients)
    else -> null
}

@Composable
internal fun EditorContext(model: Model, visibility: StatusVisibility, error: String?) {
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
        if (error != null || visibility == StatusVisibility.DIRECT) {
            Text(
                error ?: stringResource(Res.string.inbox_recipients),
                style = text.bodySmall,
                color = if (error != null) colors.error else colors.onSurfaceVariant,
            )
        }
    }
}

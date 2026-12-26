package com.sedsoftware.tackle.compose.ui.discover

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.compose.designsystem.control.ButtonPriority
import com.sedsoftware.tackle.compose.designsystem.control.MulberryButton
import com.sedsoftware.tackle.compose.designsystem.control.sheetMaxWidth
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasGlyph
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasIcon
import com.sedsoftware.tackle.compose.designsystem.theme.TackleShapes
import com.sedsoftware.tackle.compose.model.TackleImageParams
import com.sedsoftware.tackle.compose.ui.CompositionLocalProviders.LocalReadingPreferences
import com.sedsoftware.tackle.compose.widget.TackleImage
import com.sedsoftware.tackle.discover.discovery.DiscoveryComponent
import com.sedsoftware.tackle.discover.discovery.DiscoveryComponent.Article
import com.sedsoftware.tackle.domain.model.PreviewCard
import com.sedsoftware.tackle.utils.extension.webDestination
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.common_cancel
import tackle.shared.compose.generated.resources.discovery_actions
import tackle.shared.compose.generated.resources.discovery_link_posts
import tackle.shared.compose.generated.resources.discovery_site

@Composable
internal fun ArticleCard(card: PreviewCard, enabled: Boolean, modifier: Modifier = Modifier, open: () -> Unit) {
    val label = stringResource(Res.string.discovery_actions)
    val colors = MaterialTheme.colorScheme
    Row(
        modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp).clip(TackleShapes.media)
            .background(colors.surfaceVariant).clickable(enabled, role = Role.Button, onClickLabel = label, onClick = open)
            .heightIn(min = 48.dp).padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        if (LocalReadingPreferences.current.expandMedia != "hide_all" && card.image.isNotBlank()) {
            TackleImage(
                card.image, TackleImageParams(card.blurhash, 1f), null,
                Modifier.size(80.dp).clip(TackleShapes.control), contentScale = ContentScale.Crop,
            )
        }
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    webDestination(card.url)?.host ?: label, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                AtlasGlyph(AtlasIcon.MATERIAL_EXPAND_MORE)
            }
            Text(card.title.ifBlank { card.url }, style = MaterialTheme.typography.titleMedium,
                maxLines = 3, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
internal fun ArticleSheet(component: DiscoveryComponent, article: Article, supported: Boolean, failed: () -> Unit) {
    val handler = LocalUriHandler.current
    val dismiss = { component.onDismissArticle(article) }
    ModalBottomSheet(
        sheetMaxWidth = sheetMaxWidth(),
        onDismissRequest = dismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = TackleShapes.sheet, containerColor = MaterialTheme.colorScheme.surface,
    ) {
        val first = remember { FocusRequester() }
        LaunchedEffect(article) {
            withFrameNanos { }
            first.requestFocus()
        }
        ArticleActions(
            article.card.url, supported, dismiss,
            site = {
                component.onWebsite(article)?.let { url ->
                    runCatching { handler.openUri(url) }.onFailure { failed() }
                }
            },
            posts = {
                if (component.model.value.article === article) component.onOpenLink(article.card.url)
            },
            first = first,
        )
    }
}

@Composable
internal fun ArticleActions(
    url: String,
    supported: Boolean,
    dismiss: () -> Unit,
    site: () -> Unit,
    posts: () -> Unit,
    first: FocusRequester = remember { FocusRequester() },
) {
    val valid = webDestination(url)?.url == url
    Column(
        Modifier.fillMaxWidth().onPreviewKeyEvent {
            if (it.key == Key.Escape && it.type == KeyEventType.KeyDown) {
                dismiss()
                true
            } else false
        }.verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(stringResource(Res.string.discovery_actions), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
        SelectionContainer { Text(url, style = MaterialTheme.typography.bodyMedium) }
        if (valid) {
            MulberryButton(stringResource(Res.string.discovery_site), site, Modifier.fillMaxWidth().focusRequester(first),
                icon = AtlasIcon.MATERIAL_OPEN_IN_NEW)
            if (supported) {
                MulberryButton(
                    stringResource(Res.string.discovery_link_posts), posts, Modifier.fillMaxWidth(), priority = ButtonPriority.Secondary,
                )
            }
        }
        val cancel = if (valid) Modifier else Modifier.focusRequester(first)
        MulberryButton(stringResource(Res.string.common_cancel), dismiss, cancel.fillMaxWidth(), priority = ButtonPriority.Text)
    }
}

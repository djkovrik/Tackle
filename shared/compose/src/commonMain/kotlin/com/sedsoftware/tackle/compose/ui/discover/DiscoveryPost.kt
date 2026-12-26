package com.sedsoftware.tackle.compose.ui.discover

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.compose.designsystem.theme.TackleShapes
import com.sedsoftware.tackle.compose.extension.getSimplifiedDate
import com.sedsoftware.tackle.compose.model.TackleImageParams
import com.sedsoftware.tackle.compose.ui.CompositionLocalProviders.LocalReadingPreferences
import com.sedsoftware.tackle.compose.widget.TackleImage
import com.sedsoftware.tackle.domain.model.Status
import com.sedsoftware.tackle.domain.model.activeFilters
import com.sedsoftware.tackle.domain.model.type.FilterAction
import com.sedsoftware.tackle.domain.model.type.FilterContext
import com.sedsoftware.tackle.domain.model.type.MediaAttachmentType
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.common_time_now
import tackle.shared.compose.generated.resources.editor_warning_hint
import tackle.shared.compose.generated.resources.quotes_filtered
import tackle.shared.compose.generated.resources.quotes_open
import tackle.shared.compose.generated.resources.scheduled_media
import tackle.shared.compose.generated.resources.status_hidden_media
import tackle.shared.compose.generated.resources.thread_open

@Composable
internal fun DiscoveryPost(row: Status, modifier: Modifier = Modifier, open: () -> Unit) {
    val filters = row.activeFilters(FilterContext.PUBLIC).map { it.filter.filterAction }
    if (FilterAction.HIDE in filters) return
    val post = row.reblog ?: row
    val warning = post.spoilerText.ifEmpty { row.spoilerText }
    val preferences = LocalReadingPreferences.current
    val label = stringResource(Res.string.thread_open)
    Column(
        modifier.fillMaxWidth().clickable(role = Role.Button, onClickLabel = label, onClick = open)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        PostAuthor(post)
        when {
            filters.any { it != FilterAction.BLUR } -> Notice(stringResource(Res.string.quotes_filtered))
            warning.isNotEmpty() && !preferences.expandSpoilers ->
                Notice("${stringResource(Res.string.editor_warning_hint)} · $warning")
            else -> {
                val hidden = FilterAction.BLUR in filters || when (preferences.expandMedia) {
                    "hide_all" -> true
                    "show_all" -> false
                    else -> row.sensitive || post.sensitive
                }
                PostSummary(post, hidden)
            }
        }
    }
}

@Composable
private fun PostAuthor(post: Status) {
    val author = post.account
    val date = post.createdAtShort.getSimplifiedDate()
    val time = if (date.first == -1) stringResource(Res.string.common_time_now) else "${date.first}${stringResource(date.second)}"
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        TackleImage(author.avatar, null, null, Modifier.size(36.dp).clip(TackleShapes.avatar), contentScale = ContentScale.Crop)
        Column(Modifier.weight(1f)) {
            Text(author.displayName.ifBlank { author.username }, style = MaterialTheme.typography.titleMedium,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("@${author.acct}", color = muted, style = MaterialTheme.typography.bodySmall,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text(time, color = muted, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun PostSummary(post: Status, hidden: Boolean) {
    val text = post.contentAsPlainText
    val photo = if (hidden) null else post.mediaAttachments.firstOrNull {
        it.type == MediaAttachmentType.IMAGE && it.previewUrl.isNotBlank()
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (text.isNotBlank()) {
                Text(text, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, maxLines = 3, overflow = TextOverflow.Ellipsis)
            }
            if (photo != null) {
                val size = if (text.isBlank()) Modifier.fillMaxWidth().aspectRatio(2f) else Modifier.size(64.dp)
                TackleImage(photo.previewUrl, TackleImageParams(photo.blurhash, 1f), photo.description.takeIf { it.isNotBlank() },
                    size.clip(TackleShapes.control), contentScale = ContentScale.Crop)
            }
        }
        if (hidden && post.mediaAttachments.isNotEmpty()) {
            Notice(stringResource(Res.string.status_hidden_media))
        } else if (text.isBlank() && photo == null) {
            Text(stringResource(if (post.mediaAttachments.isEmpty()) Res.string.quotes_open else Res.string.scheduled_media))
        }
    }
}

@Composable
private fun Notice(message: String) {
    Text(
        message, Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceVariant, TackleShapes.control)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        style = MaterialTheme.typography.bodyMedium,
    )
}

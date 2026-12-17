package com.sedsoftware.tackle.compose.ui.media

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.domain.model.MediaAttachment
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.status_content_downloading

internal fun MediaAttachment.downloadName(): Pair<String, String> {
    val file = url.substringBefore('?').substringBefore('#').substringAfterLast('/')
    val name = file.substringBeforeLast('.').ifBlank { "attachment" }
    val extension = file.substringAfterLast('.', "").ifBlank { "bin" }
    return name to extension
}

@Composable
internal fun MediaDownloadProgress(progress: Float, modifier: Modifier = Modifier) {
    val bar = modifier.fillMaxWidth().padding(horizontal = 16.dp)
    val track = MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)
    if (progress > 0f) {
        LinearProgressIndicator(progress = { progress }, trackColor = track, modifier = bar)
    } else {
        Column(modifier = bar) {
            LinearProgressIndicator(trackColor = track, modifier = Modifier.fillMaxWidth())
            Text(
                text = stringResource(Res.string.status_content_downloading),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
            )
        }
    }
}

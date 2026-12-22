package com.sedsoftware.tackle.compose.ui.media

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sedsoftware.tackle.compose.designsystem.theme.mulberryColorScheme
import com.sedsoftware.tackle.domain.model.MediaAttachment
import com.sedsoftware.tackle.main.viewmedia.ViewMediaComponent
import io.github.vinceglb.filekit.PlatformFile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.photo_saved
import tackle.shared.compose.generated.resources.status_content_downloading
import kotlin.math.roundToInt

internal fun MediaAttachment.downloadName(): Pair<String, String> {
    val file = url.substringBefore('?').substringBefore('#').substringAfterLast('/')
    val name = file.substringBeforeLast('.').ifBlank { "attachment" }
    val extension = file.substringAfterLast('.', "").ifBlank { "bin" }
    return name to extension
}

// Native dialogs can fail with platform-specific exceptions. Cancellation must still propagate.
@Suppress("TooGenericExceptionCaught")
internal suspend fun ViewMediaComponent.savePhoto(
    photo: MediaAttachment,
    choose: suspend (name: String, extension: String) -> PlatformFile?,
) {
    val result = beginPhotoSave(photo.id) ?: return
    val (name, extension) = photo.downloadName()
    var destination: PlatformFile? = null
    try {
        destination = choose(name, extension)
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (failure: Exception) {
        if (currentCoroutineContext().isActive) onPickerFailure(failure)
    } finally {
        result(if (currentCoroutineContext().isActive) destination else null)
    }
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

private const val PERCENT = 100

@Composable
internal fun PhotoDownloadProgress(progress: Float, done: Boolean, modifier: Modifier = Modifier) {
    val accent = mulberryColorScheme(true).primary
    val track = mulberryColorScheme(true).secondaryContainer
    val style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp)
    Row(
        modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (done) {
            Text(stringResource(Res.string.photo_saved), Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = style)
        } else if (progress > 0f) {
            LinearProgressIndicator(progress = { progress }, modifier = Modifier.weight(1f), color = accent, trackColor = track)
            Text("${(progress * PERCENT).roundToInt()}%", style = style)
        } else {
            LinearProgressIndicator(modifier = Modifier.weight(1f), color = accent, trackColor = track)
            Text(stringResource(Res.string.status_content_downloading), style = style)
        }
    }
}

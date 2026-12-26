package com.sedsoftware.tackle.compose.ui.media

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sedsoftware.tackle.compose.designsystem.theme.mulberryColorScheme
import com.sedsoftware.tackle.compose.ui.CompositionLocalProviders.LocalFileKitDialogSettings
import com.sedsoftware.tackle.domain.model.MediaAttachment
import com.sedsoftware.tackle.main.viewmedia.ViewMediaComponent
import io.github.vinceglb.filekit.FileKit
import io.github.vinceglb.filekit.PlatformFile
import io.github.vinceglb.filekit.dialogs.openFileSaver
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.status_content_downloading

internal fun MediaAttachment.downloadName(): Pair<String, String> {
    val file = url.substringBefore('?').substringBefore('#').substringAfterLast('/')
    val name = file.substringBeforeLast('.').ifBlank { "attachment" }
    val extension = file.substringAfterLast('.', "").ifBlank { "bin" }
    return name to extension
}

// Native dialogs can fail with platform-specific exceptions. Cancellation must still propagate.
internal suspend fun ViewMediaComponent.savePhoto(
    photo: MediaAttachment,
    choose: suspend (name: String, extension: String) -> PlatformFile?,
) {
    saveAttachment(photo, beginPhotoSave(photo.id) ?: return, choose)
}

internal suspend fun ViewMediaComponent.saveVideo(
    video: MediaAttachment,
    choose: suspend (name: String, extension: String) -> PlatformFile?,
) {
    saveAttachment(video, beginVideoSave(video) ?: return, choose)
}

@Suppress("TooGenericExceptionCaught")
private suspend fun ViewMediaComponent.saveAttachment(
    item: MediaAttachment,
    result: (PlatformFile?) -> Unit,
    choose: suspend (String, String) -> PlatformFile?,
) {
    val (name, extension) = item.downloadName()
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

private const val PERCENT = 100

@Composable
internal fun MediaDownloadProgress(progress: Float, done: Boolean, saved: String, modifier: Modifier = Modifier) {
    val accent = mulberryColorScheme(true).primary
    val track = mulberryColorScheme(true).secondaryContainer
    val style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp)
    Row(
        modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (done) {
            Text(saved, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = style)
        } else if (progress > 0f) {
            LinearProgressIndicator(progress = { progress }, modifier = Modifier.weight(1f), color = accent, trackColor = track)
            Text("${(progress * PERCENT).roundToInt()}%", style = style)
        } else {
            LinearProgressIndicator(modifier = Modifier.weight(1f), color = accent, trackColor = track)
            Text(stringResource(Res.string.status_content_downloading), style = style)
        }
    }
}

@Composable
internal fun platformPicker(): (suspend (String, String) -> PlatformFile?)? {
    val settings = LocalFileKitDialogSettings.current ?: return null
    return { name, extension ->
        FileKit.openFileSaver(suggestedName = name, extension = extension, dialogSettings = settings)
    }
}

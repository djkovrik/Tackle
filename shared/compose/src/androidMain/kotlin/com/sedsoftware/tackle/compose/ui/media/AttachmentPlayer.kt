package com.sedsoftware.tackle.compose.ui.media

import MediaPlayer
import VideoPlayer
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.sedsoftware.tackle.domain.model.MediaAttachment
import com.sedsoftware.tackle.domain.model.type.MediaAttachmentType

internal actual val requiresVideoInsets: Boolean = false

@Composable
internal actual fun AttachmentPlayer(attachment: MediaAttachment, modifier: Modifier) {
    if (attachment.type == MediaAttachmentType.AUDIO) {
        MediaPlayer(
            modifier = modifier,
            url = attachment.url,
            startTime = MaterialTheme.colorScheme.onSurface,
            endTime = MaterialTheme.colorScheme.onSurface,
            volumeIconColor = MaterialTheme.colorScheme.primary,
            playIconColor = MaterialTheme.colorScheme.primary,
            sliderTrackColor = MaterialTheme.colorScheme.primary,
            sliderIndicatorColor = MaterialTheme.colorScheme.primary,
            showControls = false,
            autoPlay = false,
            headers = emptyMap(),
        )
    } else {
        VideoPlayer(modifier = modifier, url = attachment.url, showControls = false, autoPlay = true)
    }
}

package com.sedsoftware.tackle.compose.ui.media

import VideoPlayer
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.sedsoftware.tackle.domain.model.MediaAttachment
import com.sedsoftware.tackle.domain.model.type.MediaAttachmentType

private val audioPlayback = AudioPlayback(::AndroidAudio)

internal actual val requiresVideoInsets: Boolean = false

@Composable
internal actual fun AttachmentPlayer(attachment: MediaAttachment, modifier: Modifier) {
    if (attachment.type == MediaAttachmentType.AUDIO) {
        AudioControls(attachment, audioPlayback, modifier)
    } else {
        VideoPlayer(modifier = modifier, url = attachment.url, showControls = false, autoPlay = true)
    }
}

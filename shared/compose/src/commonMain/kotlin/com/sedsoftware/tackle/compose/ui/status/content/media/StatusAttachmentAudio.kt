package com.sedsoftware.tackle.compose.ui.status.content.media

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.sedsoftware.tackle.compose.designsystem.theme.TackleSpacing
import com.sedsoftware.tackle.compose.ui.media.AttachmentPlayer
import com.sedsoftware.tackle.domain.model.MediaAttachment

@Composable
internal fun StatusAttachmentAudio(
    displayedAttachment: MediaAttachment,
    modifier: Modifier = Modifier,
) {
    AttachmentPlayer(
        attachment = displayedAttachment,
        modifier = modifier.padding(top = TackleSpacing.postBlock),
    )
}

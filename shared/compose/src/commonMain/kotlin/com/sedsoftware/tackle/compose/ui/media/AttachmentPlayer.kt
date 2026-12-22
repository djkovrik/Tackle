package com.sedsoftware.tackle.compose.ui.media

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.sedsoftware.tackle.domain.model.MediaAttachment

@Composable
internal expect fun AttachmentPlayer(attachment: MediaAttachment, modifier: Modifier = Modifier)

package com.sedsoftware.tackle.compose.ui.media

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.awt.SwingPanel
import com.sedsoftware.tackle.domain.model.MediaAttachment
import com.sedsoftware.tackle.domain.model.type.MediaAttachmentType
import javafx.application.Platform
import javafx.embed.swing.JFXPanel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.media_unavailable
import java.net.URI

private val runtime = DesktopMediaRuntime {
    Platform.startup {}
    Platform.setImplicitExit(false)
}

internal actual val requiresVideoInsets: Boolean = true

@Composable
internal actual fun AttachmentPlayer(attachment: MediaAttachment, modifier: Modifier) {
    DesktopAttachmentPlayer(attachment, runtime, modifier)
}

@Composable
internal fun DesktopAttachmentPlayer(attachment: MediaAttachment, runtime: DesktopMediaRuntime, modifier: Modifier = Modifier) {
    key(attachment.id, attachment.url, attachment.type) {
        if (attachment.type == MediaAttachmentType.AUDIO) {
            AudioControls(attachment, runtime.audio, modifier)
        } else {
            val playback = remember { DesktopPlayback() }
            Box(modifier = modifier, contentAlignment = Alignment.Center) {
                if (playback.failed) {
                    Text(stringResource(Res.string.media_unavailable))
                } else {
                    ActivePlayer(attachment, playback, runtime)
                }
            }
        }
    }
}

@Composable
private fun ActivePlayer(attachment: MediaAttachment, playback: DesktopPlayback, runtime: DesktopMediaRuntime) {
    var initialized by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        val uri = runCatching { URI(attachment.url) }.getOrNull()
        if (uri?.host == null || uri.scheme?.lowercase() !in setOf("http", "https")) {
            playback.failed = true
        } else if (withContext(Dispatchers.IO) { runtime.available }) {
            initialized = true
        } else {
            playback.failed = true
        }
    }
    if (initialized) {
        PlayerSurface(attachment, playback)
    } else {
        CircularProgressIndicator()
    }
}

@Composable
private fun PlayerSurface(attachment: MediaAttachment, playback: DesktopPlayback) {
    val panel = remember { runCatching { JFXPanel() }.getOrNull() }
    if (panel == null) {
        Text(stringResource(Res.string.media_unavailable))
    } else {
        PlaybackControls(attachment, playback, panel)
    }
}

@Composable
private fun PlaybackControls(attachment: MediaAttachment, playback: DesktopPlayback, panel: JFXPanel) {
    DisposableEffect(playback) {
        playback.start(attachment.url, panel, loop = attachment.type == MediaAttachmentType.GIFV)
        onDispose { playback.dispose() }
    }
    SwingPanel(factory = { panel }, modifier = Modifier.fillMaxSize())
}

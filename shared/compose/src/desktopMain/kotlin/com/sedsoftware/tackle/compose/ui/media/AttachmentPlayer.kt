package com.sedsoftware.tackle.compose.ui.media

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.awt.SwingPanel
import com.sedsoftware.tackle.compose.ui.CompositionLocalProviders.LocalVideoBack
import com.sedsoftware.tackle.domain.model.MediaAttachment
import com.sedsoftware.tackle.domain.model.type.MediaAttachmentType
import javafx.application.Platform
import javafx.embed.swing.JFXPanel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.net.URI

private const val VIDEO_SAMPLE_MS = 250L
private val runtime = DesktopMediaRuntime {
    Platform.startup {}
    Platform.setImplicitExit(false)
}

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
            VideoHost(attachment, modifier) { session, labels ->
                ActivePlayer(session, labels, runtime)
            }
        }
    }
}

@Composable
private fun ActivePlayer(session: VideoPlayback, labels: VideoLabels, runtime: DesktopMediaRuntime) {
    var panel by remember { mutableStateOf<JFXPanel?>(null) }
    LaunchedEffect(session) {
        val uri = runCatching { URI(session.item.url) }.getOrNull()
        if (uri?.host == null || uri.scheme?.lowercase() !in setOf("http", "https")) {
            session.fail()
        } else if (withContext(Dispatchers.IO) { runtime.available }) {
            runCatching { JFXPanel() }.onSuccess { panel = it }.onFailure { session.fail() }
        } else {
            session.fail()
        }
    }
    val surface = panel
    if (surface == null) {
        CircularProgressIndicator()
        return
    }
    val back by rememberUpdatedState(LocalVideoBack.current)
    val playback = remember(session) { DesktopPlayback(session, surface) { back() } }
    // Keep a paintable Compose strip when controls disappear. A fully covered Skia canvas
    // can blank the whole Swing interop surface on the software renderer.
    val edge = with(LocalDensity.current) { 1.toDp() }
    SwingPanel(factory = { surface }, modifier = Modifier.fillMaxSize().padding(top = edge))
    DisposableEffect(playback) {
        playback.start()
        onDispose { playback.dispose() }
    }
    val state = session.state
    val interaction = session.interaction
    LaunchedEffect(playback, state, labels, interaction) { playback.render(state, labels, interaction) }
    LaunchedEffect(playback) {
        while (isActive) {
            playback.poll()
            delay(VIDEO_SAMPLE_MS)
        }
    }
}

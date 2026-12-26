package com.sedsoftware.tackle.compose.ui.media

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.sedsoftware.tackle.domain.model.MediaAttachment
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.common_retry
import tackle.shared.compose.generated.resources.media_unavailable

@Composable
internal fun VideoHost(
    attachment: MediaAttachment,
    modifier: Modifier = Modifier,
    content: @Composable (VideoPlayback, VideoLabels) -> Unit,
) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var retry by remember(attachment.id, attachment.url, attachment.type) { mutableIntStateOf(0) }
    Box(modifier.background(Color.Black), contentAlignment = Alignment.Center) {
        key(attachment.id, attachment.url, attachment.type, lifecycle, retry) {
            val session = remember { VideoPlayback(attachment) }
            val url = attachment.url
            if (session.closed && !session.state.failed) {
                // The lifecycle ended while the viewer was still composed.
                Unit
            } else if (session.state.failed || !(url.startsWith("https://", true) || url.startsWith("http://", true))) {
                VideoFailure { retry++ }
            } else {
                VideoEffects(session, lifecycle)
                content(session, videoLabels())
            }
        }
    }
}

@Composable
internal fun VideoFailure(retry: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(stringResource(Res.string.media_unavailable), color = Color.White)
        TextButton(onClick = retry) {
            Text(stringResource(Res.string.common_retry), color = Color.White)
        }
    }
}

@Composable
private fun VideoEffects(session: VideoPlayback, lifecycle: Lifecycle) {
    val binding = LocalVideoBinding.current
    DisposableEffect(session, binding) {
        binding?.session = session
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> session.setForeground(false)
                Lifecycle.Event.ON_DESTROY -> session.close()
                Lifecycle.Event.ON_START -> session.setForeground(true)
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        if (!lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) session.setForeground(false)
        if (lifecycle.currentState == Lifecycle.State.DESTROYED) session.close()
        onDispose {
            lifecycle.removeObserver(observer)
            if (binding != null && binding.session === session) binding.session = null
            session.close()
        }
    }
    val state = session.state
    if (!state.ready) {
        LaunchedEffect(session) {
            delay(PREPARE_TIMEOUT_MS)
            if (!session.state.ready) session.fail()
        }
    }
    if (state.visible && session.canAutoHide) {
        val interaction = session.interaction
        LaunchedEffect(interaction) {
            delay(HIDE_DELAY_MS)
            if (session.interaction == interaction && session.canAutoHide) {
                session.toggleControls()
            }
        }
    }
}

private const val PREPARE_TIMEOUT_MS = 15_000L
private const val HIDE_DELAY_MS = 3_000L

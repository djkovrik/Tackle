package com.sedsoftware.tackle.compose.ui.media

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import com.sedsoftware.tackle.compose.ui.CompositionLocalProviders.LocalFileKitDialogSettings
import com.sedsoftware.tackle.compose.ui.CompositionLocalProviders.LocalNavAnimatedVisibilityScope
import com.sedsoftware.tackle.compose.ui.CompositionLocalProviders.LocalSharedTransitionScope
import com.sedsoftware.tackle.compose.ui.status.StatusPreviewStubs
import com.sedsoftware.tackle.main.viewmedia.integration.ViewMediaComponentPreview
import io.github.vinceglb.filekit.dialogs.FileKitDialogSettings
import com.sedsoftware.tackle.compose.ui.statuslist.StatusListContent
import com.sedsoftware.tackle.statuslist.integration.StatusListComponentPreview
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.compose.theme.TackleTheme
import com.sedsoftware.tackle.compose.ui.status.content.media.StatusAttachmentAudio
import com.sedsoftware.tackle.domain.model.MediaAttachment
import com.sedsoftware.tackle.domain.model.type.MediaAttachmentType.*

private val cases = listOf(
    "tone.mp3" to AUDIO,
    "tone" to AUDIO,
    "tone.mp3?v=1&case=q" to AUDIO,
    "tone.mp3?hint=audio" to AUDIO,
    "clip.mp4" to VIDEO,
    "silent.mp4" to GIFV,
).map { (path, type) ->
    MediaAttachment(path, type, "http://127.0.0.1:18158/$path", "", "", "", "", null)
}

private val audioCases = cases.filter { it.type == AUDIO }
private val videos = cases.filter { it.type != AUDIO }
private val feedIndex = cases.size + videos.size

@Composable
fun AudioProbe() = TackleTheme {
    var selected by remember { mutableStateOf(-1) }
    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.safeContentPadding().padding(horizontal = 16.dp)) {
            Text("M01a.1 / VARIANT")
            if (selected < 0) {
                LazyColumn {
                    items(cases.size) { index ->
                        Button(onClick = { selected = index }) { Text(cases[index].id) }
                    }
                    items(videos.size) { index ->
                        Button(onClick = { selected = cases.size + index }) { Text("Viewer / " + videos[index].id) }
                    }
                    item { Button(onClick = { selected = feedIndex }) { Text("Feed") } }
                    item { Spacer(Modifier.height(680.dp)) }
                    items(audioCases.size) { AudioCase(audioCases[it]) }
                    item { Spacer(Modifier.height(900.dp)) }
                }
            } else {
                Button(onClick = { selected = -1 }) { Text("Back") }
                when {
                    selected == feedIndex -> ProbeFeed()
                    selected >= cases.size -> ProbeViewer(videos[selected - cases.size])
                    cases[selected].type == AUDIO -> AudioCase(cases[selected])
                    else -> {
                        val item = cases[selected]
                        Text("${item.type} / ${item.id}")
                        AttachmentPlayer(item, Modifier.fillMaxWidth().aspectRatio(16f / 9f))
                    }
                }
            }
        }
    }
}

@Composable
private fun AudioCase(item: MediaAttachment) {
    Text("AUDIO / ${item.id}")
    val scale = LocalDensity.current.density
    StatusAttachmentAudio(item, Modifier.onSizeChanged {
        println("M01a.1 ${item.id} outerPx=$it density=$scale")
    })
}

@Composable
private fun ProbeFeed() {
    val preview = remember {
        val stub = StatusPreviewStubs.status
        val account = stub.account.copy(
            username = "probe", acct = "probe", url = "", uri = "", avatar = "", avatarStatic = "",
            header = "", headerStatic = "", displayName = "Local fixture",
        )
        StatusListComponentPreview(
            statuses = List(3) { audioCases }.flatten().mapIndexed { index, item ->
                stub.copy(
                    id = index.toString(), uri = "", url = "", account = account,
                    mediaAttachments = listOf(item), application = null,
                )
            }
        )
    }
    StatusListContent(preview)
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
private fun ProbeViewer(item: MediaAttachment) {
    val preview = remember(item) { ViewMediaComponentPreview(item, progress = 0f) }
    SharedTransitionLayout {
        CompositionLocalProvider(
            LocalSharedTransitionScope provides this,
            LocalFileKitDialogSettings provides remember { FileKitDialogSettings.createDefault() },
        ) {
            AnimatedVisibility(visible = true) {
                CompositionLocalProvider(LocalNavAnimatedVisibilityScope provides this) {
                    VideoViewerContent(preview)
                }
            }
        }
    }
}

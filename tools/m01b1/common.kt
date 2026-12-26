package com.sedsoftware.tackle.compose.ui.media

import androidx.compose.animation.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import kotlin.time.TimeSource
import androidx.compose.ui.unit.dp
import com.arkivanov.decompose.value.MutableValue
import com.sedsoftware.tackle.compose.theme.TackleTheme
import com.sedsoftware.tackle.compose.ui.CompositionLocalProviders.LocalFileKitDialogSettings
import com.sedsoftware.tackle.compose.ui.CompositionLocalProviders.LocalNavAnimatedVisibilityScope
import com.sedsoftware.tackle.compose.ui.CompositionLocalProviders.LocalSharedTransitionScope
import com.sedsoftware.tackle.domain.model.MediaAttachment
import com.sedsoftware.tackle.domain.model.type.MediaAttachmentType.*
import com.sedsoftware.tackle.main.viewmedia.ViewMediaComponent
import com.sedsoftware.tackle.main.viewmedia.integration.ViewMediaComponentPreview
import io.github.vinceglb.filekit.dialogs.FileKitDialogSettings
import kotlinx.coroutines.delay

private val samples = listOf(
    "clip.mp4" to VIDEO, "silent.mp4" to GIFV,
    "clip" to VIDEO, "silent" to GIFV,
    "clip.mp4?v=1&case=q" to VIDEO, "silent.mp4?v=1&case=q" to GIFV,
    "motion.mp4" to VIDEO, "remux.mp4" to VIDEO, "missing.mp4" to VIDEO, "slow.mp4" to VIDEO,
).map { (path, type) ->
    MediaAttachment(path, type, "http://127.0.0.1:18158/$path", "", "", "", "", null)
}

private var opening = 0
private val epoch = TimeSource.Monotonic.markNow()

private fun Modifier.measureProbe(label: String) = onGloballyPositioned {
    val b = it.boundsInWindow()
    println("M01b.1 box $label ${b.left.toInt()} ${b.top.toInt()} ${b.right.toInt()} ${b.bottom.toInt()}")
}

internal class VideoSession(val item: MediaAttachment) {
    private val id = ++opening
    var state by mutableStateOf("loading")
    var position by mutableStateOf(0L)
    var length by mutableStateOf<Long?>(null)
    var visible by mutableStateOf(true)
    var transport: (Boolean) -> Unit = {}
    var seek: (Long) -> Unit = {}
    var closed = false
        private set
    private var count = 0

    fun log(event: String) = println("M01b.1 s=$id t=${epoch.elapsedNow().inWholeMilliseconds} ${item.id} $event")

    fun report(status: String, at: Double, duration: Double) {
        if (closed || state == "error") return
        if (at.isFinite() && at >= 0) position = at.toLong()
        length = duration.takeIf { it.isFinite() && it > 0 }?.toLong()
        state = status
        log("$status at=$position duration=$length")
    }

    fun fail(reason: String) {
        if (!closed && state != "error") {
            state = "error"
            log("error $reason")
        }
    }

    fun input(owner: String, action: String) {
        if (closed || state == "error") return
        log("#${++count} $owner $action before=$position")
        when (action) {
            "controls" -> visible = !visible
            "center" -> transport(state != "playing")
            else -> length?.let { end ->
                val target = when (action) {
                    "left" -> position - 10000
                    "right" -> position + 10000
                    else -> end / 2
                }.coerceIn(0L, end)
                log("seek request=$target")
                seek(target)
            }
        }
    }

    fun close() {
        closed = true
        transport = {}
        seek = {}
        log("close")
    }
}

@Composable
internal expect fun Candidate(session: VideoSession, revision: Int)

@Composable
internal fun ComposeInput(session: VideoSession) {
    Box(Modifier.fillMaxSize().pointerInput(session) {
        detectTapGestures(
            onTap = { session.input("Compose", "controls") },
            onDoubleTap = { session.input("Compose", if (it.x < size.width / 2f) "left" else "right") },
        )
    }, contentAlignment = Alignment.Center) {
        if (session.visible) {
            Button(onClick = { session.input("Compose", "center") }) {
                Text(if (session.state == "playing") "Pause" else "Play")
            }
        }
    }
}

@Composable
fun VideoProbe() = TackleTheme {
    var mode by remember { mutableStateOf("Closed") }
    var index by remember { mutableStateOf(0) }
    var revision by remember { mutableStateOf(0) }
    val item = samples[index]
    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.safeContentPadding()) {
            Row {
                listOf("Viewer", "Native", "Close").forEach { label ->
                    TextButton(modifier = Modifier.measureProbe(label), onClick = { mode = if (label == "Close") "Closed" else label }) { Text(label) }
                }
            }
            if (mode == "Smoke") {
                AudioProbe()
            } else {
                Text("$mode ${item.type} ${item.id}")
                Row {
                    TextButton(modifier = Modifier.measureProbe("Next"), onClick = { index = (index + 1) % samples.size }) { Text("Next") }
                    TextButton(modifier = Modifier.measureProbe("30s"), onClick = { index = 6 }) { Text("30s") }
                    TextButton(modifier = Modifier.measureProbe("Size"), onClick = { revision++ }) { Text("Size $revision") }
                    TextButton(onClick = { mode = "Smoke" }) { Text("Smoke") }
                }
                Box(Modifier.weight(1f).fillMaxWidth().padding(horizontal = if (revision % 2 == 0) 0.dp else 36.dp)) {
                    when (mode) {
                        "Viewer" -> CurrentViewer(item) { mode = "Closed" }
                        "Native" -> key(item.id, item.url, item.type) { Instrumented(item, revision) }
                        else -> Unit
                    }
                }
            }
        }
    }
}

@Composable
private fun Instrumented(item: MediaAttachment, revision: Int) {
    val session = remember { VideoSession(item) }
    LaunchedEffect(session) {
        session.log("loading")
        delay(15000)
        if (session.state == "loading") session.fail("prepare timeout")
    }
    Column {
        Text("${session.state} ${session.position} / ${session.length ?: "?"} ms")
        Row {
            if (item.type == GIFV) Text("GIF")
            TextButton(modifier = Modifier.measureProbe("Seek"), onClick = { session.input("toolbar", "half") }) { Text("Seek 50%") }
        }
        if (session.state != "error") {
            Box(Modifier.align(Alignment.CenterHorizontally).aspectRatio(if (revision % 2 == 0) 16f / 9f else 1f)
                .measureProbe("Surface").onSizeChanged { session.log("surface=$it") }) {
                Candidate(session, revision)
            }
        }
    }
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
private fun CurrentViewer(item: MediaAttachment, close: () -> Unit) {
    val id = remember { ++opening }
    LaunchedEffect(item) { println("M01b.1 Viewer s=$id t=${epoch.elapsedNow().inWholeMilliseconds} requested=${item.id}") }
    val preview = remember { ViewMediaComponentPreview(item, 0f) }
    val component = remember {
        object : ViewMediaComponent by preview {
            override val model = MutableValue(preview.model.value)
            override fun onBack() = close()
        }
    }
    SideEffect {
        if (component.model.value.attachments.first() != item) {
            component.model.value = component.model.value.copy(attachments = listOf(item))
        }
    }
    SharedTransitionLayout {
        CompositionLocalProvider(
            LocalSharedTransitionScope provides this,
            LocalFileKitDialogSettings provides remember { FileKitDialogSettings.createDefault() },
        ) {
            AnimatedVisibility(visible = true) {
                CompositionLocalProvider(LocalNavAnimatedVisibilityScope provides this) {
                    VideoViewerContent(component)
                }
            }
        }
    }
}

package com.sedsoftware.tackle.compose.ui.media

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.awt.SwingPanel
import com.sedsoftware.tackle.domain.model.type.MediaAttachmentType.GIFV
import java.awt.EventQueue
import javafx.animation.PauseTransition
import javafx.application.Platform
import javafx.embed.swing.JFXPanel
import javafx.scene.Scene
import javafx.scene.layout.StackPane
import javafx.scene.media.Media
import javafx.scene.media.MediaPlayer
import javafx.scene.media.MediaView
import javafx.scene.paint.Color
import javafx.scene.text.Text
import javafx.util.Duration
import kotlinx.coroutines.*

@Composable
internal actual fun Candidate(session: VideoSession, revision: Int) {
    var ready by remember { mutableStateOf(false) }
    LaunchedEffect(session) {
        if (withContext(Dispatchers.IO) { runtime.available }) ready = true else session.fail("startup")
    }
    if (ready) {
        val panel = remember { runCatching { JFXPanel() }.getOrNull() }
        if (panel == null) {
            SideEffect { session.fail("JFXPanel") }
        } else {
            val bridge = remember { FxVideo(session, panel) }
            SwingPanel(factory = { panel }, modifier = Modifier.fillMaxSize())
            DisposableEffect(session) {
                bridge.start()
                onDispose {
                    session.close()
                    bridge.release()
                }
            }
            val shown = session.visible
            LaunchedEffect(shown) { bridge.show(shown) }
            LaunchedEffect(session) {
                while (isActive) {
                    bridge.poll()
                    delay(250)
                }
            }
        }
    }
}

private class FxVideo(private val session: VideoSession, private val panel: JFXPanel) {
    private val interval = (java.awt.Toolkit.getDefaultToolkit().getDesktopProperty("awt.multiClickInterval") as? Number)?.toDouble() ?: 500.0
    private var player: MediaPlayer? = null
    private var control: StackPane? = null
    private var label: Text? = null
    private var single: PauseTransition? = null

    private fun error(reason: Any?) = EventQueue.invokeLater { session.fail(reason.toString()) }

    private fun fx(block: () -> Unit) {
        Platform.runLater { runCatching(block).onFailure { error(it) } }
    }

    private fun input(action: String) = EventQueue.invokeLater { session.input("JavaFX", action) }

    fun start() {
        session.transport = { play -> fx { if (play) player?.play() else player?.pause() } }
        session.seek = { ms -> fx { player?.seek(Duration.millis(ms.toDouble())) } }
        fx {
            val media = Media(session.item.url)
            media.setOnError { error(media.error) }
            val p = MediaPlayer(media)
            player = p
            p.setOnError { error(p.error) }
            p.setOnHalted { error("halted") }
            p.isMute = true
            if (session.item.type == GIFV) p.cycleCount = MediaPlayer.INDEFINITE
            else p.setOnEndOfMedia { p.stop() }

            val view = MediaView(p)
            view.setOnError { error(it.mediaError) }
            val text = Text("Play").apply { fill = Color.WHITE }
            label = text
            val button = StackPane(text).apply {
                setMaxSize(96.0, 52.0)
                setPrefSize(96.0, 52.0)
                style = "-fx-background-color: #242132; -fx-background-radius: 24;"
                setOnMouseClicked { it.consume(); input("center") }
            }
            control = button
            val scene = Scene(StackPane(view, button), Color.BLACK)
            view.isPreserveRatio = true
            view.fitWidthProperty().bind(scene.widthProperty())
            view.fitHeightProperty().bind(scene.heightProperty())
            session.log("multiClick=$interval")
            val pending = PauseTransition(Duration.millis(interval + 40.0))
            single = pending
            pending.setOnFinished { input("controls") }
            // Replace the Viewer click handler in this independent scene.
            scene.setOnMouseClicked {
                pending.stop()
                when (it.clickCount) {
                    1 -> pending.playFromStart()
                    2 -> input(if (it.sceneX < scene.width / 2) "left" else "right")
                }
            }
            panel.scene = scene
            if (p.error != null || media.error != null) error(p.error ?: media.error) else p.play()
        }
    }

    fun show(visible: Boolean) = fx { control?.isVisible = visible }

    fun poll() = fx {
        player?.let { p ->
            val status = when (p.status) {
                MediaPlayer.Status.UNKNOWN, MediaPlayer.Status.READY -> "loading"
                MediaPlayer.Status.HALTED -> "error"
                else -> p.status.name.lowercase()
            }
            label?.text = if (status == "playing") "Pause" else "Play"
            val at = p.currentTime.toMillis()
            val duration = p.media.duration.toMillis().takeIf { it.isFinite() && it > 0 }
                ?: p.cycleDuration.toMillis()
            EventQueue.invokeLater { session.report(status, at, duration) }
        }
    }

    fun release() {
        session.log("FX release queued")
        fx {
            try {
                single?.stop()
                panel.scene = null
            } finally {
                val acquired = player != null
                player?.dispose()
                player = null
                check(panel.scene == null)
                session.log("released FX acquired=$acquired scene=null")
            }
        }
    }
}

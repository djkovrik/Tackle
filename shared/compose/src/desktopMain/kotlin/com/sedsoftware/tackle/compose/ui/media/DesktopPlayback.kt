package com.sedsoftware.tackle.compose.ui.media

import com.sedsoftware.tackle.domain.model.type.MediaAttachmentType
import javafx.application.Platform
import javafx.embed.swing.JFXPanel
import javafx.scene.media.AudioTrack
import javafx.scene.media.Media
import javafx.scene.media.MediaPlayer
import javafx.scene.media.MediaView
import javafx.util.Duration
import java.awt.EventQueue
import java.awt.Toolkit

internal class DesktopMediaRuntime(start: () -> Unit) {
    val audio = AudioPlayback { FxAudio(this) }

    // A failed native startup can leave JavaFX partially initialized. Never retry it in this JVM.
    val available: Boolean by lazy { runCatching(start).isSuccess }
}

internal class DesktopPlayback(
    private val session: VideoPlayback,
    private val panel: JFXPanel,
    private val back: () -> Unit,
) : VideoDriver {
    private val interval = (Toolkit.getDefaultToolkit().getDesktopProperty("awt.multiClickInterval") as? Number)?.toDouble() ?: 500.0
    @Volatile private var disposed = false

    // Only the JavaFX thread touches the native player and scene, including during teardown.
    private var player: MediaPlayer? = null
    private var generation = 0L
    private var overlay: FxVideoScene? = null

    fun start() {
        val item = session.item
        onFxThread {
            val media = Media(item.url)
            media.setOnError { event { fail() } }
            val current = MediaPlayer(media)
            player = current
            current.isMute = true
            current.setOnError { event { fail() } }
            current.setOnHalted { event { fail() } }
            // There is no Stop command in this viewer. An unexpected native stop after
            // seek/resume must not leave a "playing" panel over a frozen frame.
            current.setOnStopped {
                if (current.status == MediaPlayer.Status.STOPPED) event { fail() }
            }
            if (item.type == MediaAttachmentType.GIFV) {
                current.cycleCount = MediaPlayer.INDEFINITE
            } else {
                current.setOnEndOfMedia {
                    val position = current.currentTime.toMillis()
                    val duration = current.media.duration.toMillis()
                    val completed = generation
                    event { ended(position, duration, completed) }
                }
            }
            val view = MediaView(current)
            view.setOnError { event { fail() } }
            val controls = FxVideoScene(view, interval, ::event, back)
            overlay = controls
            panel.scene = controls.scene
            current.setOnReady { event { ready(this@DesktopPlayback) } }
            if (current.error != null || media.error != null) event { fail() }
        }
    }

    override fun play() = transport { play() }
    override fun pause() = transport { pause() }
    override fun mute(muted: Boolean) = onFxThread { player?.isMute = muted }
    override fun seek(ms: Long) = transport { seek(Duration.millis(ms.toDouble())) }

    private fun transport(action: MediaPlayer.() -> Unit) {
        val submitted = session.command
        onFxThread {
            generation = submitted
            player?.action()
        }
    }

    fun render(state: VideoState, labels: VideoLabels, interaction: Long) = onFxThread {
        overlay?.render(state, labels, interaction)
    }

    fun poll() = poll(session.command)

    private fun poll(command: Long) = onFxThread {
        val current = player ?: return@onFxThread
        if (current.status == MediaPlayer.Status.UNKNOWN) return@onFxThread
        // totalDuration is infinite for GIFV. Publish only measured positions and a single cycle.
        val position = current.currentTime.toMillis()
        val duration = current.media.duration.toMillis().takeIf { it.isFinite() && it > 0 }
            ?: current.cycleDuration.toMillis()
        val audio = current.media.tracks.any { it is AudioTrack }
        val paused = current.status == MediaPlayer.Status.PAUSED
        val buffering = current.status == MediaPlayer.Status.STALLED
        event { report(position, duration, audio, paused, command, buffering) }
    }

    fun dispose() {
        disposed = true
        Platform.runLater {
            try {
                overlay?.dispose()
                overlay = null
                panel.scene = null
            } finally {
                player?.dispose()
                player = null
            }
        }
    }

    private fun event(action: VideoPlayback.() -> Unit) {
        EventQueue.invokeLater { if (!disposed && !session.closed) session.action() }
    }

    private fun onFxThread(action: () -> Unit) {
        Platform.runLater {
            if (!disposed) runCatching(action).onFailure { event { fail() } }
        }
    }
}

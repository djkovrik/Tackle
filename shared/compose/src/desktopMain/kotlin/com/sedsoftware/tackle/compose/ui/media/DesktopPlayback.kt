package com.sedsoftware.tackle.compose.ui.media

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import javafx.application.Platform
import javafx.embed.swing.JFXPanel
import javafx.scene.Scene
import javafx.scene.layout.StackPane
import javafx.scene.media.Media
import javafx.scene.media.MediaPlayer
import javafx.scene.media.MediaView
import javafx.scene.paint.Color

internal class DesktopMediaRuntime(start: () -> Unit) {
    // A failed native startup can leave JavaFX partially initialized. Never retry it in this JVM.
    val available: Boolean by lazy { runCatching(start).isSuccess }
}

internal class DesktopPlayback {
    var failed by mutableStateOf(false)
    var ready by mutableStateOf(false)
        private set
    var playing by mutableStateOf(false)
        private set
    var position by mutableFloatStateOf(0f)
        private set
    var duration by mutableFloatStateOf(0f)
        private set

    // Only the JavaFX thread touches the native player and scene, including during teardown.
    private var player: MediaPlayer? = null
    private var panel: JFXPanel? = null

    fun start(url: String, surface: JFXPanel?, loop: Boolean) = onFxThread {
        val media = Media(url)
        media.setOnError { failed = true }
        val current = MediaPlayer(media)
        player = current
        current.setOnError { failed = true }
        current.setOnHalted { failed = true }
        current.setOnReady {
            duration = current.totalDuration.toSeconds().toFloat()
            ready = true
        }
        current.setOnPlaying { playing = true }
        current.setOnPaused { playing = false }
        current.setOnStopped { playing = false }
        if (loop) {
            current.cycleCount = MediaPlayer.INDEFINITE
        } else {
            current.setOnEndOfMedia { player?.stop() }
        }
        if (surface != null) {
            panel = surface
            surface.scene = videoScene(current)
        } else {
            current.currentTimeProperty().addListener { _, _, time ->
                position = time.toSeconds().toFloat()
            }
        }
        current.play()
    }

    fun toggle() = onFxThread {
        player?.let { current ->
            if (current.status == MediaPlayer.Status.PLAYING) current.pause() else current.play()
        }
    }

    fun dispose() = onFxThread {
        try {
            panel?.scene = null
        } finally {
            panel = null
            player?.dispose()
            player = null
        }
    }

    private fun onFxThread(action: () -> Unit) {
        Platform.runLater { runCatching(action).onFailure { failed = true } }
    }

    private fun videoScene(current: MediaPlayer): Scene {
        val view = MediaView(current)
        val scene = Scene(StackPane(view), Color.BLACK)
        view.fitWidthProperty().bind(scene.widthProperty())
        view.fitHeightProperty().bind(scene.heightProperty())
        view.isPreserveRatio = true
        view.setOnError { failed = true }
        scene.setOnMouseClicked { toggle() }
        return scene
    }
}

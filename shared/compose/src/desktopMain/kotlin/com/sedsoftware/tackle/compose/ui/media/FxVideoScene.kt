package com.sedsoftware.tackle.compose.ui.media

import javafx.animation.PauseTransition
import javafx.geometry.Insets
import javafx.geometry.Pos
import javafx.scene.AccessibleAction
import javafx.scene.AccessibleAttribute
import javafx.scene.AccessibleRole
import javafx.scene.Scene
import javafx.scene.input.KeyCode
import javafx.scene.input.KeyEvent
import javafx.scene.input.MouseButton
import javafx.scene.input.MouseEvent
import javafx.scene.layout.HBox
import javafx.scene.layout.Priority
import javafx.scene.layout.Region
import javafx.scene.layout.StackPane
import javafx.scene.media.MediaView
import javafx.scene.paint.Color
import javafx.scene.shape.Rectangle
import javafx.scene.shape.SVGPath
import javafx.scene.text.Text
import javafx.util.Duration

private const val CONTROL_SIZE = 48.0
private const val BAR_INSET = 8.0
private const val TRACK_HEIGHT = 4.0
private const val MS_PER_SECOND = 1000.0
private const val FOCUS = "-fx-border-color: #F39BCB; -fx-border-width: 2;"
private const val SCRIM = "-fx-background-color: rgba(18, 14, 23, 0.78);"
private const val PLAY = "M3 1 L21 12 L3 23 Z"
private const val PAUSE = "M3 2 H10 V22 H3 Z M14 2 H21 V22 H14 Z"
private const val SPEAKER = "M2 9 H6 L12 4 V20 L6 15 H2 Z "
private const val MUTED = SPEAKER + "M15 10 L16 9 L22 15 L21 16 Z M15 15 L21 9 L22 10 L16 16 Z"
private const val AUDIBLE = SPEAKER + "M15 8 Q19 12 15 16 L16 17 Q21 12 16 7 Z M18 5 Q25 12 18 19 L19 20 Q27 12 19 4 Z"

internal class FxVideoScene(
    view: MediaView,
    intervalMs: Double,
    private val event: (VideoPlayback.() -> Unit) -> Unit,
    back: () -> Unit,
) {
    private val single = PauseTransition(Duration.millis(intervalMs + 40.0))
    private var lastInteraction = 0L
    private var clickInteraction = 0L
    private val loading = Text().apply { fill = Color.WHITE }
    private val frame = VideoButton { event { toggleControls() } }
    private val center = VideoButton { event { togglePlay() } }
    private val sound = VideoButton { event { toggleMute() } }
    private val clock = Text().apply { fill = Color.WHITE }
    private val seekBar = VideoSlider(event)
    private val bar = HBox(BAR_INSET, clock, seekBar, sound).apply {
        style = SCRIM
        padding = Insets(0.0, BAR_INSET, 0.0, BAR_INSET)
        alignment = Pos.CENTER
        maxHeight = Region.USE_PREF_SIZE
        HBox.setHgrow(seekBar, Priority.ALWAYS)
        StackPane.setAlignment(this, Pos.BOTTOM_CENTER)
    }
    val scene = Scene(StackPane(view, frame, loading, bar, center), Color.BLACK)

    init {
        view.isPreserveRatio = true
        view.fitWidthProperty().bind(scene.widthProperty())
        view.fitHeightProperty().bind(scene.heightProperty())
        loading.isMouseTransparent = true
        center.isVisible = false
        bar.isVisible = false
        single.setOnFinished {
            val expected = clickInteraction
            event { if (interaction == expected) toggleControls() }
        }
        // The frame is a sibling behind the controls. A button or slider event cannot bubble to it.
        frame.setOnMousePressed { frame.requestFocus() }
        frame.setOnMouseClicked { click ->
            if (click.button == MouseButton.PRIMARY) {
                single.stop()
                when (click.clickCount) {
                    1 -> {
                        clickInteraction = lastInteraction
                        single.playFromStart()
                    }
                    2 -> {
                        val forward = click.sceneX >= scene.width / 2
                        event { skip(forward) }
                    }
                }
            }
        }
        scene.addEventFilter(MouseEvent.MOUSE_PRESSED) {
            if (it.target !== frame) single.stop()
            event { keyboard(false) }
        }
        scene.addEventFilter(KeyEvent.KEY_PRESSED) { key ->
            val frameAction = scene.focusOwner == frame && (key.code == KeyCode.ENTER || key.code == KeyCode.SPACE)
            if (!frameAction) event { keyboard(true) }
            when (key.code) {
                KeyCode.SPACE -> if (frameAction) event { togglePlay() } else return@addEventFilter
                KeyCode.ESCAPE -> event { back() }
                KeyCode.LEFT -> event { skip(false) }
                KeyCode.RIGHT -> event { skip(true) }
                else -> return@addEventFilter
            }
            key.consume()
        }
        scene.windowProperty().addListener { _, _, window ->
            window?.focusedProperty()?.addListener { _, _, focused ->
                if (!focused) event { keyboard(false) }
            }
        }
    }

    fun render(state: VideoState, labels: VideoLabels, interaction: Long) {
        lastInteraction = interaction
        loading.text = labels.loading
        loading.isVisible = !state.ready
        frame.accessibleText = if (state.visible) labels.hide else labels.show
        frame.accessibleHelp = "${labels.backward}, ${labels.forward}"
        center.isVisible = state.visible && state.ready
        bar.isVisible = center.isVisible
        center.update(if (state.playing) PAUSE else PLAY, if (state.playing) labels.pause else labels.play)
        sound.isVisible = state.hasAudio
        sound.isManaged = state.hasAudio
        sound.update(if (state.muted) MUTED else AUDIBLE, if (state.muted) labels.unmute else labels.mute)
        clock.text = state.time
        seekBar.update(state, labels.seek)
    }

    fun dispose() = single.stop()
}

// The product bundles JavaFX graphics, media and Swing. Expose native roles and actions
// directly on graphics nodes so screen readers can invoke the same commands as the pointer.
private class VideoButton(private val activate: () -> Unit) : StackPane() {
    private val icon = SVGPath().apply { fill = Color.WHITE }

    init {
        isFocusTraversable = true
        accessibleRole = AccessibleRole.BUTTON
        setOnMouseClicked { if (it.button == MouseButton.PRIMARY) activate() }
        setOnKeyPressed {
            if (it.code == KeyCode.ENTER || it.code == KeyCode.SPACE) {
                activate()
                it.consume()
            }
        }
        focusVisibleProperty().addListener { _, _, _ -> highlight() }
    }

    fun update(path: String, label: String) {
        if (children.isEmpty()) {
            children.add(icon)
            setPrefSize(CONTROL_SIZE, CONTROL_SIZE)
            setMinSize(CONTROL_SIZE, CONTROL_SIZE)
            setMaxSize(CONTROL_SIZE, CONTROL_SIZE)
            highlight()
        }
        if (icon.content != path) icon.content = path
        accessibleText = label
    }

    private fun highlight() {
        val background = if (children.isEmpty()) "" else SCRIM + "-fx-background-radius: 24; -fx-border-radius: 24;"
        style = background + if (isFocusVisible) FOCUS else ""
    }

    override fun executeAccessibleAction(action: AccessibleAction, vararg parameters: Any?) {
        if (action == AccessibleAction.FIRE) activate() else super.executeAccessibleAction(action, *parameters)
    }
}

private class VideoSlider(private val event: (VideoPlayback.() -> Unit) -> Unit) : StackPane() {
    private var duration = 0.0
    private var position = 0.0
    private val progress = Rectangle(0.0, 6.0, Color.web("#F39BCB"))

    init {
        accessibleRole = AccessibleRole.SLIDER
        isFocusTraversable = true
        alignment = Pos.CENTER_LEFT
        setPrefSize(CONTROL_SIZE, CONTROL_SIZE)
        // A track bound to our width must not become the minimum on the next layout.
        minWidth = CONTROL_SIZE
        val track = Rectangle(0.0, TRACK_HEIGHT, Color.GRAY)
        track.widthProperty().bind(widthProperty())
        track.isMouseTransparent = true
        progress.isMouseTransparent = true
        children.addAll(track, progress)
        focusVisibleProperty().addListener { _, _, focused -> style = if (focused) FOCUS else "" }
        widthProperty().addListener { _, _, _ -> refresh() }
        setOnMousePressed { if (it.button == MouseButton.PRIMARY) event { scrub(true) } }
        setOnMouseDragged {
            if (it.isPrimaryButtonDown) {
                event { interact() }
                progress.width = it.x.coerceIn(0.0, width)
            }
        }
        setOnMouseReleased {
            if (it.button == MouseButton.PRIMARY && width > 0) {
                val target = (duration * (it.x / width).coerceIn(0.0, 1.0)).toLong()
                event { scrub(false); seek(target) }
            }
        }
    }

    fun update(state: VideoState, label: String) {
        duration = state.durationMs?.toDouble() ?: 0.0
        position = state.positionMs.toDouble()
        accessibleText = label
        isDisable = duration <= 0
        if (!isPressed) refresh()
        notifyAccessibleAttributeChanged(AccessibleAttribute.VALUE)
    }

    private fun refresh() {
        progress.width = if (duration > 0) width * (position / duration).coerceIn(0.0, 1.0) else 0.0
    }

    override fun queryAccessibleAttribute(attribute: AccessibleAttribute, vararg parameters: Any?): Any? =
        when (attribute) {
            AccessibleAttribute.MIN_VALUE -> 0.0
            AccessibleAttribute.MAX_VALUE -> duration / MS_PER_SECOND
            AccessibleAttribute.VALUE -> position / MS_PER_SECOND
            else -> super.queryAccessibleAttribute(attribute, *parameters)
        }

    override fun executeAccessibleAction(action: AccessibleAction, vararg parameters: Any?) {
        when (action) {
            AccessibleAction.INCREMENT -> event { skip(true) }
            AccessibleAction.DECREMENT -> event { skip(false) }
            AccessibleAction.SET_VALUE -> (parameters.firstOrNull() as? Number)?.let { seconds ->
                event { seek((seconds.toDouble() * MS_PER_SECOND).toLong()) }
            }
            else -> super.executeAccessibleAction(action, *parameters)
        }
    }
}

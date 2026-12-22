package com.sedsoftware.tackle.compose.ui.media

import javafx.application.Platform
import javafx.beans.value.ChangeListener
import javafx.scene.media.Media
import javafx.scene.media.MediaPlayer
import javafx.util.Duration
import java.awt.EventQueue
import java.net.URI
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import javax.swing.Timer
import kotlin.math.abs

private const val COMMAND_TIMEOUT_MS = 8000
private const val SEEK_TOLERANCE_MS = 350
private const val POLL_INTERVAL_MS = 250

// Submit teardown and subsequent starts in order, even while the toolkit is starting.
private val sender = Executors.newSingleThreadExecutor { Thread(it, "audio-submit").apply { isDaemon = true } }
private val blocked = AtomicBoolean()

internal class FxAudio(private val runtime: DesktopMediaRuntime) : AudioDriver {
    private lateinit var events: AudioDriver.Events
    private val cancelled = AtomicBoolean()
    private val failed = AtomicBoolean()
    private val deadlines = mutableMapOf<Long, Timer>() // Swing only
    @Volatile private var latest = -1L
    private val pollPending = AtomicBoolean()
    private val poll = Timer(POLL_INTERVAL_MS) {
        if (active() && pollPending.compareAndSet(false, true)) {
            submit {
                pollPending.set(false)
                guarded { player?.let { measure(it, generation) } }
            }
        }
    }

    // Confined to the JavaFX application thread.
    private var media: Media? = null
    private var player: MediaPlayer? = null
    private var generation = 0L
    private var sample = 0L
    private var history = FxEnd(0)
    private var tracking = false
    private var knownDuration: Double? = null
    private var target: Long? = null
    private val waiting = ArrayDeque<() -> Unit>()
    private var clock: ChangeListener<Duration>? = null

    private fun active() = !cancelled.get() && !failed.get()

    private fun fail() {
        if (failed.compareAndSet(false, true)) {
            EventQueue.invokeLater { if (!cancelled.get()) events.failed() }
        }
    }

    private fun submit(teardown: Boolean = false, action: () -> Unit) {
        sender.execute {
            if (runtime.available) {
                runCatching { Platform.runLater { action() } }.onFailure {
                    if (teardown) blocked.set(true) else fail()
                }
            } else if (!teardown) {
                fail()
            }
        }
    }

    private fun guarded(action: () -> Unit) {
        if (active()) {
            runCatching {
                check(!blocked.get())
                action()
            }.onFailure { fail() }
        }
    }

    private fun report(command: Long, event: AudioDriver.Events.() -> Unit) {
        EventQueue.invokeLater {
            if (active()) {
                deadlines.remove(command)?.stop()
                events.event()
            }
        }
    }

    private fun send(command: Long, action: () -> Unit) {
        if (!active() || command <= latest) return
        latest = command
        deadlines[command] = Timer(COMMAND_TIMEOUT_MS) { fail() }.apply {
            isRepeats = false
            start()
        }
        submit {
            guarded {
                waiting.addLast {
                    generation = command
                    history = FxEnd(command)
                    sample = 0
                    action()
                }
                drain()
            }
        }
    }

    private fun drain() {
        while (active() && target == null && waiting.isNotEmpty()) waiting.removeFirst().invoke()
    }

    override fun prepare(url: String, events: AudioDriver.Events) {
        this.events = events
        send(0) {
            require(URI(url).host != null)
            val source = Media(url)
            media = source
            source.setOnError { fail() }
            if (!active()) return@send
            val current = MediaPlayer(source)
            player = current
            current.setOnError { fail() }
            current.setOnHalted { fail() }
            current.setOnReady {
                guarded {
                    if (current.status == MediaPlayer.Status.READY) {
                        measure(current, 0)
                        report(0) {
                            poll.start()
                            ready()
                        }
                    }
                }
            }
            if (source.error != null || current.error != null) fail()
        }
    }

    override fun play(command: Long) = send(command) {
        val current = checkNotNull(player)
        observe(current, command)
        current.setOnPlaying {
            guarded {
                if (generation == command && current.status == MediaPlayer.Status.PLAYING) {
                    measure(current, command)
                    report(command) { playing(command) }
                }
            }
        }
        if (active()) {
            tracking = true
            history.sample(now(), current.currentTime.toMillis())
            current.play()
        }
    }

    override fun pause(command: Long) = send(command) {
        val current = checkNotNull(player)
        tracking = false
        observe(current, command)
        current.setOnPaused {
            guarded {
                if (generation == command && current.status == MediaPlayer.Status.PAUSED) {
                    measure(current, command)
                    report(command) { paused(command) }
                }
            }
        }
        current.pause()
    }

    override fun seek(milliseconds: Long, command: Long) = send(command) {
        val current = checkNotNull(player)
        observe(current, command)
        target = milliseconds
        current.seek(Duration.millis(milliseconds.toDouble()))
    }

    private fun observe(current: MediaPlayer, command: Long) {
        clock?.let { current.currentTimeProperty().removeListener(it) }
        val listener = ChangeListener<Duration> { _, _, _ ->
            guarded { if (command == generation) measure(current, command) }
        }
        clock = listener
        current.currentTimeProperty().addListener(listener)
        current.setOnEndOfMedia {
            guarded {
                if (generation == command && latest == command) onEnd(current, command)
            }
        }
    }

    private fun onEnd(current: MediaPlayer, command: Long) {
        val verdict = history.end(
            latest, active(), current.error != null || current.media.error != null || current.status == MediaPlayer.Status.HALTED,
            target != null, current.status == MediaPlayer.Status.PLAYING && tracking,
            now(), current.currentTime.toMillis(), current.totalDuration.toMillis(), knownDuration, expectsPlayback = tracking,
        )
        deliverEnd(command, { latest }, ::active) {
            when (verdict) {
                FxVerdict.IGNORE -> Unit
                FxVerdict.FINITE_END, FxVerdict.UNKNOWN_END -> events.ended(command)
                else -> fail()
            }
        }
    }

    private fun measure(current: MediaPlayer, command: Long) {
        val position = current.currentTime.toMillis()
        val total = current.totalDuration.toMillis().takeIf { it.isFinite() && it > 0 }
        if (knownDuration == null && total != null) knownDuration = total
        if (!position.isFinite()) return
        // JavaFX has no seek-complete event. Publish only observed positions, never the requested time.
        val seek = target
        if (seek != null && abs(position - seek) > SEEK_TOLERANCE_MS) return
        if (tracking && current.status == MediaPlayer.Status.PLAYING && command == latest) {
            history.sample(now(), position)
        }
        val index = sample++
        EventQueue.invokeLater {
            if (active()) {
                if (seek != null) deadlines.remove(command)?.stop()
                events.timeline(command, index, position.toLong(), total, total != null)
            }
        }
        if (seek != null) {
            target = null
            Platform.runLater { guarded { drain() } }
        }
    }

    override fun release(): Boolean {
        cancelled.set(true)
        poll.stop()
        deadlines.values.forEach { it.stop() }
        deadlines.clear()
        submit(teardown = true) {
            waiting.clear()
            runCatching {
                try {
                    media?.setOnError(null)
                    player?.let { current ->
                        clock?.let { current.currentTimeProperty().removeListener(it) }
                        current.stop()
                    }
                } finally {
                    player?.dispose()
                    player = null
                    media = null
                }
            }.onFailure { blocked.set(true) }
        }
        return !blocked.get()
    }

    private fun now(): Long = TimeUnit.NANOSECONDS.toMillis(System.nanoTime())
}

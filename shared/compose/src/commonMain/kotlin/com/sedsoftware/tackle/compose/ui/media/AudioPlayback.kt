package com.sedsoftware.tackle.compose.ui.media

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.sedsoftware.tackle.domain.model.MediaAttachment
import com.sedsoftware.tackle.domain.model.type.MediaAttachmentType

// Commands and callbacks are serialized on the UI thread.
internal interface AudioDriver {
    fun prepare(url: String, events: Events)
    fun play(command: Long)
    fun pause(command: Long)
    fun seek(milliseconds: Long, command: Long)

    // True only after queued starts are cancelled and teardown is guaranteed
    // to precede any subsequent start on the shared native queue.
    fun release(): Boolean

    interface Events {
        fun ready()
        fun playing(command: Long)
        fun paused(command: Long)
        fun timeline(command: Long, sample: Long, positionMs: Long, durationMs: Double?, seekable: Boolean)
        fun ended(command: Long)
        fun failed()
    }
}

internal enum class AudioPhase { Idle, Preparing, Starting, Playing, Pausing, Paused, Failed, Blocked }

internal data class AudioReading(
    val phase: AudioPhase = AudioPhase.Idle,
    val positionMs: Long = 0,
    val durationMs: Long? = null,
    val canSeek: Boolean = false,
    val seeking: Boolean = false,
)

internal class AudioPlayback(private val create: () -> AudioDriver) {
    private var active: Attempt? = null
    private var closed = false
    private var releasing = false
    var blocked by mutableStateOf(false)
        private set

    fun bind(attachment: MediaAttachment): Binding? =
        if (!closed && attachment.type == MediaAttachmentType.AUDIO) Binding(attachment) else null

    fun dispose() {
        closed = true
        active?.finish()
    }

    inner class Binding internal constructor(attachment: MediaAttachment) {
        private val url = attachment.url

        init {
            require(attachment.type == MediaAttachmentType.AUDIO)
        }

        var reading by mutableStateOf(AudioReading())
            internal set
        private var removed = false

        fun play() {
            if (closed || removed) return
            if (blocked || releasing) return
            when (reading.phase) {
                AudioPhase.Idle, AudioPhase.Failed -> prepare()
                AudioPhase.Paused -> current()?.start()
                else -> Unit
            }
        }

        private fun prepare() {
            if (!url.startsWith("https://", true) && !url.startsWith("http://", true)) {
                reading = AudioReading(AudioPhase.Failed)
                return
            }
            active?.finish()
            if (closed || removed || blocked) return
            val driver = runCatching(create).getOrElse {
                reading = AudioReading(AudioPhase.Failed)
                return
            }
            val attempt = Attempt(this, driver)
            active = attempt
            reading = AudioReading(AudioPhase.Preparing)
            attempt.send { driver.prepare(url, attempt) }
        }

        fun pause() {
            if (reading.phase == AudioPhase.Playing) current()?.pause()
        }

        fun seek(milliseconds: Long) {
            val total = reading.durationMs ?: return
            if (reading.canSeek && (reading.phase == AudioPhase.Playing || reading.phase == AudioPhase.Paused)) {
                // The exact endpoint is a terminal command, even while paused.
                // Do not race a platform completion against seek-to-duration.
                if (milliseconds >= total) stop() else current()?.seek(milliseconds.coerceAtLeast(0L))
            }
        }

        fun stop() {
            current()?.finish()
            if (!blocked) reading = AudioReading()
        }

        fun dispose() {
            removed = true
            stop()
        }

        private fun current(): Attempt? = active?.takeIf { it.owner === this }
    }

    private inner class Attempt(val owner: Binding, val driver: AudioDriver) : AudioDriver.Events {
        private var generation = 0L
        private var latestSample = -1L

        fun send(action: () -> Unit) {
            runCatching(action).onFailure { failed() }
        }

        fun finish(result: AudioPhase = AudioPhase.Idle) {
            if (active !== this) return
            active = null
            releasing = true
            owner.reading = AudioReading(result)
            try {
                blocked = !runCatching { driver.release() }.getOrDefault(false)
            } finally {
                releasing = false
            }
            if (blocked) owner.reading = AudioReading(AudioPhase.Blocked)
        }

        override fun ready() {
            if (active === this && owner.reading.phase == AudioPhase.Preparing) start()
        }

        private fun advance(): Long {
            latestSample = -1L
            return ++generation
        }

        fun start() {
            owner.reading = owner.reading.copy(phase = AudioPhase.Starting)
            send { driver.play(advance()) }
        }

        fun pause() {
            owner.reading = owner.reading.copy(phase = AudioPhase.Pausing)
            send { driver.pause(advance()) }
        }

        fun seek(milliseconds: Long) {
            // Do not accept another seek before this generation publishes a position.
            // Pause/Resume may still queue behind the native seek.
            owner.reading = owner.reading.copy(canSeek = false, seeking = true)
            send { driver.seek(milliseconds, advance()) }
        }

        override fun playing(command: Long) = acknowledge(command, AudioPhase.Starting, AudioPhase.Playing)
        override fun paused(command: Long) = acknowledge(command, AudioPhase.Pausing, AudioPhase.Paused)

        private fun acknowledge(command: Long, expected: AudioPhase, next: AudioPhase) {
            if (active === this && command == generation && owner.reading.phase == expected) {
                owner.reading = owner.reading.copy(phase = next)
            }
        }

        override fun timeline(command: Long, sample: Long, positionMs: Long, durationMs: Double?, seekable: Boolean) {
            if (active !== this || command != generation || sample <= latestSample) return
            latestSample = sample
            val total = durationMs?.takeIf { it.isFinite() && it >= 1 && it < Long.MAX_VALUE.toDouble() }?.toLong()
            owner.reading = owner.reading.copy(
                positionMs = positionMs.coerceIn(0L, total ?: Long.MAX_VALUE),
                durationMs = total,
                canSeek = seekable && total != null,
                seeking = false,
            )
        }

        override fun ended(command: Long) {
            if (command == generation) finish()
        }

        override fun failed() = finish(AudioPhase.Failed)
    }
}

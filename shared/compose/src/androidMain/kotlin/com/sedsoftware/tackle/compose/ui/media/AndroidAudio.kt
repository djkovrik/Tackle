package com.sedsoftware.tackle.compose.ui.media

import android.media.MediaPlayer
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.os.SystemClock

// Process lifetime. No second queue on Back, Activity recreation or teardown timeout.
private object Lane {
    val ui = Handler(Looper.getMainLooper())
    lateinit var worker: Handler
        private set
    private val startup = ArrayDeque<Runnable>()
    private var started = false

    init {
        object : HandlerThread("attachment-audio") {
            override fun onLooperPrepared() {
                worker = Handler(checkNotNull(Looper.myLooper()))
                ui.post {
                    started = true
                    while (startup.isNotEmpty()) {
                        if (!worker.post(startup.removeFirst())) blocked = true
                    }
                }
            }
        }.start()
    }

    // UI only. Avoid waiting for HandlerThread.getLooper() on the caller.
    fun enqueue(action: Runnable): Boolean {
        if (started) return worker.post(action)
        startup.addLast(action)
        return true
    }
    @Volatile var blocked = false
    var live: AndroidAudio? = null // worker only
}

internal class AndroidAudio : AudioDriver {
    private var events: AudioDriver.Events? = null
    private var requested = 0L
    private var busy = false
    private val pending = ArrayDeque<() -> Unit>()
    @Volatile private var closed = false
    private val timeout = Runnable { fail() }
    private val barrier = Runnable { Lane.blocked = true }

    // Confined to the player looper.
    private var player: MediaPlayer? = null
    private var generation = 0L
    private var sample = 0L
    private var seeking = false
    private var wantsPlayback = false
    private var completedDuringSeek = false
    private var canSeek = true
    private var terminal = false
    private var expected: Boolean? = null
    private val tick = Runnable { guarded { measure() } }

    private fun fail() {
        if (!closed) events?.failed()
    }

    private fun guardTime(ms: Long) {
        Lane.ui.removeCallbacks(timeout)
        Lane.ui.postDelayed(timeout, ms)
    }

    private fun guarded(body: () -> Unit) {
        if (closed || terminal) return
        runCatching {
            check(!Lane.blocked)
            body()
        }.onFailure { errorEvent() }
    }

    private fun errorEvent() {
        if (closed || terminal) return
        terminal = true
        Lane.ui.post { fail() }
    }

    private fun submit(command: Long, action: () -> Unit) {
        if (closed) return
        requested = command
        if (Lane.blocked || pending.size >= MAX_PENDING) return fail()
        pending.addLast {
            busy = true
            guardTime(if (command == 0L) PREPARE_TIMEOUT_MS else COMMAND_TIMEOUT_MS)
            if (!Lane.enqueue {
                guarded {
                    Lane.worker.removeCallbacks(tick)
                    generation = command
                    sample = 0
                    action()
                }
            }) fail()
        }
        dispatch()
    }

    private fun dispatch() {
        if (!busy && !closed && pending.isNotEmpty()) pending.removeFirst().invoke()
    }

    private fun reply(cmd: Long, done: Boolean, send: AudioDriver.Events.() -> Unit) {
        Lane.ui.post {
            if (closed) return@post
            if (Lane.blocked) return@post fail()
            // Last poll of an older command cannot extend a successor's deadline.
            if (done || (!busy && cmd == requested)) guardTime(COMMAND_TIMEOUT_MS)
            if (done) busy = false
            events?.send()
            dispatch()
        }
    }

    override fun prepare(url: String, events: AudioDriver.Events) {
        this.events = events
        submit(0) {
            check(Lane.live == null)
            val p = MediaPlayer()
            player = p
            Lane.live = this
            p.setOnErrorListener { _, _, _ ->
                errorEvent()
                true
            }
            p.setOnInfoListener { _, what, _ ->
                if (what == MediaPlayer.MEDIA_INFO_NOT_SEEKABLE) canSeek = false
                false
            }
            p.setOnCompletionListener { guarded { complete(p) } }
            p.setOnPreparedListener { guarded { reply(0, true) { ready() } } }
            p.setOnSeekCompleteListener {
                guarded {
                    if (seeking) {
                        seeking = false
                        // An old end can arrive while a backward seek is in progress.
                        // Only the position after OnSeekComplete identifies the landing.
                        if (wantsPlayback && !p.isPlaying) {
                            if (completedDuringSeek && p.duration > 0 && p.currentPosition >= p.duration) return@guarded complete(p)
                            p.start()
                        }
                        completedDuringSeek = false
                        measure(seekDone = true)
                    }
                }
            }
            p.setDataSource(url)
            if (!closed) p.prepareAsync()
        }
    }

    private fun complete(p: MediaPlayer) {
        if (seeking) {
            completedDuringSeek = true
            return
        }
        // Ignore callbacks queued before a newer seek or restart.
        if (p.isPlaying || !wantsPlayback) return
        val cmd = generation
        Lane.ui.post {
            if (!closed && cmd == requested) events?.ended(cmd)
        }
    }

    override fun play(command: Long) = change(command, true)
    override fun pause(command: Long) = change(command, false)

    private fun change(cmd: Long, run: Boolean) = submit(cmd) {
        val p = checkNotNull(player)
        wantsPlayback = run
        expected = run
        if (!closed) {
            if (run) p.start() else p.pause()
            measure()
        }
    }

    @Suppress("DEPRECATION")
    override fun seek(milliseconds: Long, command: Long) = submit(command) {
        completedDuringSeek = false
        seeking = true
        checkNotNull(player).seekTo(milliseconds.toInt())
    }

    private fun measure(seekDone: Boolean = false) {
        val p = checkNotNull(player)
        val cmd = generation
        val n = sample++
        val running = p.isPlaying
        val at = p.currentPosition.toLong()
        val total = p.duration.takeIf { it > 0 }?.toDouble()
        val seekable = canSeek && total != null
        val ack = expected?.takeIf { it == running }
        if (ack != null) expected = null
        reply(cmd, ack != null || seekDone) {
            if (ack == true) playing(cmd) else if (ack == false) paused(cmd)
            if (at >= 0) timeline(cmd, n, at, total, seekable)
        }
        if (!closed) Lane.worker.postDelayed(tick, POLL_INTERVAL_MS)
    }

    override fun release(): Boolean {
        if (closed) return !Lane.blocked
        closed = true
        events = null
        pending.clear()
        Lane.ui.removeCallbacks(timeout)
        val deadline = SystemClock.elapsedRealtime() + COMMAND_TIMEOUT_MS
        Lane.ui.postDelayed(barrier, COMMAND_TIMEOUT_MS)
        if (!Lane.enqueue {
            Lane.worker.removeCallbacks(tick)
            runCatching {
                player?.release()
                player = null
                if (Lane.live === this) Lane.live = null
            }.onFailure { Lane.blocked = true }
            if (SystemClock.elapsedRealtime() >= deadline) Lane.blocked = true
            Lane.ui.removeCallbacks(barrier)
        }) Lane.blocked = true
        return !Lane.blocked
    }
}

private const val POLL_INTERVAL_MS = 125L
private const val PREPARE_TIMEOUT_MS = 8000L
private const val COMMAND_TIMEOUT_MS = 3000L
private const val MAX_PENDING = 4

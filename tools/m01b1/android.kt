package com.sedsoftware.tackle.compose.ui.media

import android.graphics.Matrix
import android.graphics.SurfaceTexture
import android.media.MediaPlayer
import android.os.Build
import android.view.Surface
import android.view.TextureView
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import com.sedsoftware.tackle.domain.model.type.MediaAttachmentType.GIFV
import kotlinx.coroutines.*

@Composable
internal actual fun Candidate(session: VideoSession, revision: Int) {
    val bridge = remember { AndroidVideo(session) }
    Box(Modifier.fillMaxSize()) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { TextureView(it).apply { surfaceTextureListener = bridge } },
            update = { bridge.view = it },
        )
        ComposeInput(session)
    }
    DisposableEffect(bridge) {
        onDispose {
            session.close()
            bridge.release()
        }
    }
    LaunchedEffect(bridge) {
        while (isActive) {
            bridge.poll()
            delay(250)
        }
    }
}

private class AndroidVideo(private val session: VideoSession) : TextureView.SurfaceTextureListener {
    var view: TextureView? = null
    private var player: MediaPlayer? = null
    private var surface: Surface? = null
    private var ready = false
    private var ended = false

    private fun guarded(action: () -> Unit) {
        if (!session.closed && session.state != "error") {
            runCatching(action).onFailure { session.fail(it.toString()) }
        }
    }

    override fun onSurfaceTextureAvailable(texture: SurfaceTexture, width: Int, height: Int) = guarded {
        val output = Surface(texture)
        surface = output
        val existing = player
        if (existing != null) {
            existing.setSurface(output)
            fit()
        } else {
            val p = MediaPlayer()
            player = p
            p.setSurface(output)
            p.setVolume(0f, 0f)
            p.isLooping = session.item.type == GIFV
            p.setOnErrorListener { _, what, extra -> session.fail("MediaPlayer $what/$extra"); true }
            p.setOnVideoSizeChangedListener { _, _, _ -> guarded { fit() } }
            p.setOnCompletionListener { ended = true }
            p.setOnPreparedListener {
                guarded {
                    ready = true
                    fit()
                    session.transport = { play ->
                        guarded { if (play) { ended = false; p.start() } else p.pause() }
                    }
                    session.seek = { target ->
                        guarded {
                            ended = false
                            if (Build.VERSION.SDK_INT >= 26) p.seekTo(target, MediaPlayer.SEEK_CLOSEST)
                            else p.seekTo(target.toInt())
                        }
                    }
                    p.start()
                }
            }
            p.setDataSource(session.item.url)
            p.prepareAsync()
        }
    }

    private fun fit() {
        val v = view ?: return
        val p = player ?: return
        if (!ready || minOf(v.width, v.height, p.videoWidth, p.videoHeight) <= 0) return
        val ratio = (p.videoWidth.toFloat() / p.videoHeight) / (v.width.toFloat() / v.height)
        v.setTransform(Matrix().apply {
            setScale(minOf(1f, ratio), minOf(1f, 1f / ratio), v.width / 2f, v.height / 2f)
        })
    }

    override fun onSurfaceTextureSizeChanged(texture: SurfaceTexture, width: Int, height: Int) = guarded { fit() }
    override fun onSurfaceTextureUpdated(texture: SurfaceTexture) = Unit
    override fun onSurfaceTextureDestroyed(texture: SurfaceTexture): Boolean {
        guarded { player?.setSurface(null) }
        surface?.release()
        surface = null
        return true
    }

    fun poll() = guarded {
        if (ready) player?.let {
            val state = if (ended) "ended" else if (it.isPlaying) "playing" else "paused"
            session.report(state, it.currentPosition.toDouble(), it.duration.toDouble())
        }
    }

    fun release() {
        view?.surfaceTextureListener = null
        player?.release()
        player = null
        surface?.release()
        surface = null
        check(view?.surfaceTextureListener == null && surface == null && player == null)
        session.log("released Android detached")
    }
}

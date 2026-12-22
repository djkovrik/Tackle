package com.sedsoftware.tackle.compose.ui.media

import android.graphics.Matrix
import android.graphics.SurfaceTexture
import android.media.MediaPlayer
import android.os.Build
import android.view.Surface
import android.view.TextureView
import android.view.View
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import com.sedsoftware.tackle.domain.model.MediaAttachment
import com.sedsoftware.tackle.domain.model.type.MediaAttachmentType
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

private val audioPlayback = AudioPlayback(::AndroidAudio)
private const val VIDEO_SAMPLE_MS = 250L

@Composable
internal actual fun AttachmentPlayer(attachment: MediaAttachment, modifier: Modifier) {
    if (attachment.type == MediaAttachmentType.AUDIO) {
        AudioControls(attachment, audioPlayback, modifier)
    } else {
        MobileVideo(attachment, modifier) { session ->
            val video = remember(session) { AndroidVideoDriver(session) }
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { context ->
                    TextureView(context).apply {
                        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                        video.attach(this)
                    }
                },
            )
            DisposableEffect(video) {
                onDispose { video.release() }
            }
            LaunchedEffect(video) {
                while (isActive && !session.closed) {
                    video.poll()
                    delay(VIDEO_SAMPLE_MS)
                }
            }
        }
    }
}

// The TextureView can lose its Surface without a new opening. Keep the decoder and position.
private class AndroidVideoDriver(private val session: VideoPlayback) : TextureView.SurfaceTextureListener, VideoDriver {
    private var view: TextureView? = null
    private var surface: Surface? = null
    private var player: MediaPlayer? = null
    private var prepared = false
    private var started = false
    private var buffering = false
    private var seeking = false
    private var hasAudio = false

    fun attach(textureView: TextureView) {
        view = textureView
        textureView.surfaceTextureListener = this
    }

    private fun guarded(action: () -> Unit) {
        if (view != null && !session.closed) runCatching(action).onFailure { session.fail() }
    }

    override fun onSurfaceTextureAvailable(texture: SurfaceTexture, width: Int, height: Int) = guarded {
        val output = Surface(texture)
        surface = output
        val existing = player
        if (existing == null) {
            prepare(output)
        } else {
            existing.setSurface(output)
            fit()
        }
    }

    private fun prepare(output: Surface) {
        val p = MediaPlayer()
        player = p
        p.setSurface(output)
        p.setVolume(0f, 0f)
        p.isLooping = session.item.type == MediaAttachmentType.GIFV
        p.setOnErrorListener { _, _, _ ->
            guarded { session.fail() }
            true
        }
        p.setOnInfoListener { _, info, _ ->
            when (info) {
                MediaPlayer.MEDIA_INFO_BUFFERING_START -> buffering = true
                MediaPlayer.MEDIA_INFO_BUFFERING_END -> buffering = false
            }
            false
        }
        p.setOnSeekCompleteListener { seeking = false }
        p.setOnVideoSizeChangedListener { _, _, _ -> guarded { fit() } }
        p.setOnCompletionListener {
            guarded {
                if (!p.isPlaying) {
                    started = false
                    session.ended(p.currentPosition.toDouble(), p.duration.toDouble())
                }
            }
        }
        p.setOnPreparedListener {
            guarded {
                hasAudio = p.trackInfo.any { it.trackType == MediaPlayer.TrackInfo.MEDIA_TRACK_TYPE_AUDIO }
                prepared = true
                fit()
                session.ready(this)
                poll()
            }
        }
        p.setDataSource(session.item.url)
        p.prepareAsync()
    }

    override fun play() = guarded {
        player?.start()
        started = true
    }

    override fun pause() = guarded {
        if (started) player?.pause()
        started = false
    }

    override fun mute(muted: Boolean) = guarded {
        val volume = if (muted) 0f else 1f
        player?.setVolume(volume, volume)
    }

    @Suppress("DEPRECATION")
    override fun seek(ms: Long) = guarded {
        seeking = true
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) player?.seekTo(ms, MediaPlayer.SEEK_CLOSEST)
        else player?.seekTo(ms.toInt())
    }

    private fun fit() {
        val v = view ?: return
        val p = player ?: return
        if (!prepared || minOf(v.width, v.height, p.videoWidth, p.videoHeight) <= 0) return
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
        if (prepared) player?.let {
            session.report(
                it.currentPosition.toDouble(), it.duration.toDouble(), hasAudio,
                nativePaused = !buffering && !seeking && !it.isPlaying,
                buffering = buffering || seeking,
            )
        }
    }

    fun release() {
        view?.surfaceTextureListener = null
        view = null
        try {
            player?.release()
        } finally {
            player = null
            surface?.release()
            surface = null
        }
    }
}

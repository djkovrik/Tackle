package com.sedsoftware.tackle.compose.ui.media

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf

internal class VideoBinding {
    var session by mutableStateOf<VideoPlayback?>(null)
}

@Suppress("CompositionLocalAllowlist")
internal val LocalVideoBinding = staticCompositionLocalOf<VideoBinding?> { null }

package com.sedsoftware.tackle.compose.ui.media

import androidx.compose.runtime.Composable
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.media_backward
import tackle.shared.compose.generated.resources.media_forward
import tackle.shared.compose.generated.resources.media_hide_controls
import tackle.shared.compose.generated.resources.media_loading
import tackle.shared.compose.generated.resources.media_mute
import tackle.shared.compose.generated.resources.media_pause
import tackle.shared.compose.generated.resources.media_play
import tackle.shared.compose.generated.resources.media_seek
import tackle.shared.compose.generated.resources.media_show_controls
import tackle.shared.compose.generated.resources.media_unmute

internal data class VideoLabels(
    val play: String,
    val pause: String,
    val mute: String,
    val unmute: String,
    val seek: String,
    val show: String,
    val hide: String,
    val loading: String,
    val backward: String,
    val forward: String,
)

@Composable
internal fun videoLabels() = VideoLabels(
    stringResource(Res.string.media_play),
    stringResource(Res.string.media_pause),
    stringResource(Res.string.media_mute),
    stringResource(Res.string.media_unmute),
    stringResource(Res.string.media_seek),
    stringResource(Res.string.media_show_controls),
    stringResource(Res.string.media_hide_controls),
    stringResource(Res.string.media_loading),
    stringResource(Res.string.media_backward),
    stringResource(Res.string.media_forward),
)

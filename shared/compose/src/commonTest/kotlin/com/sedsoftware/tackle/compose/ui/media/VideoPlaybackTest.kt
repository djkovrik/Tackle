package com.sedsoftware.tackle.compose.ui.media

import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isNull
import com.sedsoftware.tackle.domain.model.MediaAttachment
import com.sedsoftware.tackle.domain.model.type.MediaAttachmentType
import kotlin.test.Test

class VideoPlaybackTest {
    private val video = MediaAttachment("id", MediaAttachmentType.VIDEO, "https://example.org/clip", "", "", "", "", null)
    private val session = VideoPlayback(video)
    private val calls = mutableListOf<String>()
    private val driver = object : VideoDriver {
        override fun play() { calls.add("play") }
        override fun pause() { calls.add("pause") }
        override fun mute(muted: Boolean) { calls.add("mute $muted") }
        override fun seek(ms: Long) { calls.add("seek $ms") }
    }

    @Test
    fun mutePrecedesPlaybackAndUserChoiceSurvivesPauseAndSeek() {
        session.ready(driver)
        session.report(15000.0, 30000.0, true)
        session.toggleMute()
        session.togglePlay()
        session.skip(false)
        assertThat(session.state.playing).isEqualTo(false)
        assertThat(session.state.muted).isEqualTo(false)
        assertThat(session.state.positionMs).isEqualTo(15000L)
        session.report(5000.0, 30000.0, true)
        session.togglePlay()
        assertThat(session.state.muted).isEqualTo(false)
        assertThat(calls.toList()).isEqualTo(listOf("mute true", "play", "mute false", "pause", "seek 5000", "play"))
    }

    @Test
    fun unknownDurationAndMissingAudioDisableTheirCommands() {
        session.ready(driver)
        session.report(Double.NaN, Double.POSITIVE_INFINITY, false)
        session.toggleMute()
        session.seek(1000)
        session.skip(true)
        assertThat(session.state.durationMs).isNull()
        assertThat(session.state.muted).isEqualTo(true)
        assertThat(calls.toList()).isEqualTo(listOf("mute true", "play"))
        session.report(1250.0, 4000.0, false)
        session.skip(false)
        assertThat(calls.last()).isEqualTo("seek 0")
    }

    @Test
    fun nativePauseNeedsConfirmationAfterTheLatestSeek() {
        session.ready(driver)
        session.report(5000.0, 30000.0, true)
        val before = session.command
        session.report(5000.0, 30000.0, true, nativePaused = true)
        session.skip(true)
        session.report(5000.0, 30000.0, true, nativePaused = true, sampleCommand = before)
        session.report(15000.0, 30000.0, true, nativePaused = true)
        assertThat(session.state.playing).isEqualTo(true)
        session.report(15000.0, 30000.0, true, nativePaused = true)
        assertThat(session.state.playing).isEqualTo(false)
        assertThat(session.state.visible).isEqualTo(true)
        session.togglePlay()
        assertThat(calls.takeLast(2)).isEqualTo(listOf("pause", "play"))
    }

    @Test
    fun backgroundDuringPreparationSuppressesAutoplay() {
        session.setForeground(false)
        session.ready(driver)
        assertThat("play" in calls).isEqualTo(false)
        assertThat(session.state.playing).isEqualTo(false)
        assertThat(session.state.visible).isEqualTo(true)
    }

    @Test
    fun lateEventsAndCommandsCannotReviveAClosedSession() {
        session.ready(driver)
        session.close()
        val closed = session.state
        calls.clear()
        session.ready(driver)
        session.report(1000.0, 30000.0, true)
        session.ended(4000.0, 4000.0)
        session.fail()
        session.togglePlay()
        session.close()
        assertThat(session.state).isEqualTo(closed)
        assertThat(calls.size).isEqualTo(0)
    }

    @Test
    fun videoWaitsForReplayWhileGifvLoops() {
        session.ready(driver)
        session.ended(4000.0, 4000.0)
        assertThat(session.state.playing).isEqualTo(false)
        assertThat(session.state.visible).isEqualTo(true)
        session.togglePlay()
        assertThat(calls.takeLast(2)).isEqualTo(listOf("seek 0", "play"))
        val loop = VideoPlayback(video.copy(type = MediaAttachmentType.GIFV))
        loop.ready(driver)
        loop.report(3900.0, 4000.0, false)
        loop.ended(4000.0, 4000.0)
        assertThat(loop.state.playing).isEqualTo(true)
        assertThat(loop.state.durationMs).isEqualTo(4000L)
        assertThat(calls.takeLast(2)).isEqualTo(listOf("seek 0", "play"))
    }

    @Test
    fun gifvIgnoresAnAudioTrackAndHiddenSkipsKeepThePanelHidden() {
        val loop = VideoPlayback(video.copy(type = MediaAttachmentType.GIFV))
        loop.ready(driver)
        loop.report(15000.0, 30000.0, true)
        loop.toggleMute()
        loop.toggleControls()
        loop.skip(false)
        assertThat(loop.state.hasAudio).isEqualTo(false)
        assertThat(loop.state.visible).isEqualTo(false)
        assertThat(calls.toList()).isEqualTo(listOf("mute true", "play", "seek 5000"))
        loop.report(5000.0, 30000.0, true)
        loop.report(5100.0, 30000.0, true)
        loop.viewerBusy = true
        assertThat(loop.canAutoHide).isEqualTo(false)
        loop.viewerBusy = false
        assertThat(loop.canAutoHide).isEqualTo(true)
    }

    @Test
    fun rapidAndBoundaryDoubleTapsProduceExactlyOneSkipWithoutASingleTap() {
        for (gap in listOf(0L, 1L, 95L, 350L)) {
            val taps = VideoTaps()
            assertThat(taps.tap(0, false)).isNull()
            assertThat(taps.tap(gap, false)).isEqualTo(VideoTap.Backward)
            assertThat(taps.flush()).isNull()
            assertThat(taps.tap(1000, true)).isNull()
            assertThat(taps.tap(1000 + gap, true)).isEqualTo(VideoTap.Forward)
            assertThat(taps.flush()).isNull()
        }
    }

    @Test
    fun lateOrOppositeTapsStayIndependent() {
        val taps = VideoTaps()
        assertThat(taps.tap(0, true)).isNull()
        assertThat(taps.tap(351, true)).isEqualTo(VideoTap.Single)
        assertThat(taps.tap(400, false)).isEqualTo(VideoTap.Single)
        assertThat(taps.flush()).isEqualTo(VideoTap.Single)
        assertThat(taps.flush()).isNull()
    }

    @Test
    fun repeatedAndReversedSkipsUseTheOutstandingTarget() {
        session.ready(driver)
        session.report(15000.0, 60000.0, true)
        session.skip(true)
        session.report(15100.0, 60000.0, true)
        session.skip(true)
        session.skip(false)
        assertThat(calls.takeLast(3)).isEqualTo(listOf("seek 25000", "seek 35000", "seek 25000"))
        assertThat(session.state.positionMs).isEqualTo(15100L)
        session.report(25100.0, 60000.0, true)
        session.skip(false)
        assertThat(calls.last()).isEqualTo("seek 15100")
    }

    @Test
    fun onlyClockProgressOutsideBufferingPermitsAutoHide() {
        session.ready(driver)
        assertThat(session.canAutoHide).isEqualTo(false)
        session.report(0.0, 30000.0, true)
        assertThat(session.canAutoHide).isEqualTo(false)
        session.report(500.0, 30000.0, true)
        assertThat(session.canAutoHide).isEqualTo(true)
        session.toggleControls()
        session.report(500.0, 30000.0, true)
        assertThat(session.state.visible).isEqualTo(true)
        assertThat(session.canAutoHide).isEqualTo(false)
        session.report(520.0, 30000.0, true, buffering = true)
        assertThat(session.canAutoHide).isEqualTo(false)
        session.report(750.0, 30000.0, true)
        assertThat(session.canAutoHide).isEqualTo(true)
        session.scrub(true)
        assertThat(session.canAutoHide).isEqualTo(false)
        session.scrub(false)
        assertThat(session.canAutoHide).isEqualTo(true)
    }

    @Test
    fun aBackwardSeekDiscardsAnObsoleteEndAndAcceptsTheRealOne() {
        session.ready(driver)
        session.report(29800.0, 30000.0, true)
        val old = session.command
        session.skip(false)
        session.ended(30000.0, 30000.0)
        session.report(19800.0, 30000.0, true)
        session.ended(30000.0, 30000.0, old)
        session.ended(19800.0, 30000.0)
        assertThat(session.state.playing).isEqualTo(true)
        session.ended(30000.0, 30000.0)
        assertThat(session.state.playing).isEqualTo(false)
    }
}

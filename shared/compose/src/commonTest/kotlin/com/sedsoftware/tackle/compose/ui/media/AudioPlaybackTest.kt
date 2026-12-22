package com.sedsoftware.tackle.compose.ui.media

import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isNull
import com.sedsoftware.tackle.domain.model.MediaAttachment
import com.sedsoftware.tackle.domain.model.type.MediaAttachmentType
import kotlin.test.Test

class AudioPlaybackTest {
    private val calls = mutableListOf<String>()
    private val drivers = mutableListOf<Fake>()
    private val playback = AudioPlayback { Fake(drivers.size).also { drivers.add(it) } }
    private val audio = MediaAttachment("same", MediaAttachmentType.AUDIO, "https://example.org/sound", "", "", "", "", null)
    private val row = checkNotNull(playback.bind(audio))

    @Test
    fun onlyExplicitAudioPlayPreparesTheOriginalUrl() {
        assertThat(playback.bind(audio.copy(type = MediaAttachmentType.VIDEO, url = "x.mp3"))).isNull()
        assertThat(playback.bind(audio.copy(type = MediaAttachmentType.GIFV))).isNull()
        assertThat(calls.size).isEqualTo(0)
        listOf(".mp3", "", ".mp3?v=1&case=q", ".mp3?hint=audio", "?sig=a%2Fb+Z&k=1&k=2").forEachIndexed { i, suffix ->
            val url = audio.url + suffix
            val item = checkNotNull(playback.bind(audio.copy(url = url)))
            assertThat(drivers.size).isEqualTo(i)
            item.play()
            item.play()
            assertThat(item.reading).isEqualTo(AudioReading(AudioPhase.Preparing))
            assertThat(calls.last()).isEqualTo("$i prepare $url")
            item.stop()
            drivers.last().events.ready()
            assertThat(calls.last()).isEqualTo("$i release")
        }
    }

    @Test
    fun invalidSourceCannotStartADriverOrInterruptItsOwner() {
        row.play()
        val invalid = checkNotNull(playback.bind(audio.copy(url = "file:///sound.mp3")))
        invalid.play()
        assertThat(invalid.reading.phase).isEqualTo(AudioPhase.Failed)
        assertThat(row.reading.phase).isEqualTo(AudioPhase.Preparing)
        assertThat(calls.toList()).isEqualTo(listOf("0 prepare ${audio.url}"))
    }

    @Test
    fun commandsWaitForAcknowledgementAndResumeOnTheSameDriver() {
        row.play()
        val events = drivers.single().events
        events.ready()
        events.ready()
        assertThat(row.reading.phase).isEqualTo(AudioPhase.Starting)
        events.playing(1)
        events.timeline(1, 0, 500, 12042.4, true)
        row.pause()
        row.pause()
        events.playing(1)
        assertThat(row.reading.phase).isEqualTo(AudioPhase.Pausing)
        events.paused(2)
        row.seek(-10)
        events.timeline(3, 0, 0, 12042.4, true)
        row.seek(700)
        assertThat(row.reading).isEqualTo(AudioReading(AudioPhase.Paused, 0, 12042, false, seeking = true))
        events.timeline(4, 0, 700, 12042.4, true)
        row.play()
        events.paused(2)
        events.playing(5)
        assertThat(row.reading).isEqualTo(AudioReading(AudioPhase.Playing, 700, 12042, true))
        events.ended(5)
        assertThat(row.reading).isEqualTo(AudioReading())
        assertThat(calls.toList()).isEqualTo(
            listOf("0 prepare ${audio.url}", "0 play", "0 pause", "0 seek 0", "0 seek 700", "0 play", "0 release"),
        )
    }

    @Test
    fun delayedSeekBlocksFurtherSeeksAndOldEndCannotStopNewPosition() {
        row.play()
        val events = drivers.single().events
        events.ready()
        events.playing(1)
        events.timeline(1, 0, 11900, 12042.0, true)
        row.seek(250)
        row.seek(9000)
        events.timeline(1, 1, 12042, 12042.0, true)
        events.ended(1)
        assertThat(row.reading.canSeek).isEqualTo(false)
        row.pause()
        events.timeline(2, 0, 250, 12042.0, true)
        events.paused(3)
        events.timeline(3, 0, 250, 12042.0, true)
        assertThat(row.reading).isEqualTo(AudioReading(AudioPhase.Paused, 250, 12042, true))
        assertThat(calls.takeLast(2)).isEqualTo(listOf("0 seek 250", "0 pause"))
        row.seek(12042)
        events.ended(3)
        events.failed()
        assertThat(row.reading).isEqualTo(AudioReading())
        assertThat(calls.last()).isEqualTo("0 release")
    }

    @Test
    fun playingAtEndpointReleasesWithoutNativeSeek() {
        row.play()
        val events = drivers.single().events
        events.ready()
        events.playing(1)
        events.timeline(1, 0, 20, 300.0, true)
        row.seek(301)
        events.ended(1)
        assertThat(row.reading).isEqualTo(AudioReading())
        assertThat(calls.toList()).isEqualTo(listOf("0 prepare ${audio.url}", "0 play", "0 release"))
    }

    @Test
    fun durationAndSeekabilityCanChangeWhilePlaying() {
        row.play()
        val events = drivers.single().events
        events.ready()
        events.playing(1)
        events.timeline(1, 0, 999, 800.0, false)
        assertThat(row.reading).isEqualTo(AudioReading(AudioPhase.Playing, 800, 800, false))
        row.seek(100)
        events.timeline(1, 1, -1, 800.0, true)
        assertThat(row.reading).isEqualTo(AudioReading(AudioPhase.Playing, 0, 800, true))
        listOf(null, Double.NaN, Double.POSITIVE_INFINITY, -1.0, 0.0, Double.MAX_VALUE).forEachIndexed { index, invalidDuration ->
            events.timeline(1, index + 2L, 999, invalidDuration, true)
            assertThat(row.reading).isEqualTo(AudioReading(AudioPhase.Playing, 999))
            row.seek(100)
        }
        assertThat(calls.size).isEqualTo(2)
    }

    @Test
    fun retryFencesCallbacksEvenForTheSameBinding() {
        row.play()
        val stale = drivers.single().events
        stale.failed()
        assertThat(row.reading).isEqualTo(AudioReading(AudioPhase.Failed))
        row.play()
        stale.ready()
        stale.failed()
        val fresh = drivers.last().events
        fresh.ready()
        stale.playing(1)
        stale.timeline(1, 0, 400, 500.0, true)
        stale.ended(1)
        assertThat(row.reading).isEqualTo(AudioReading(AudioPhase.Starting))
        row.stop()
        row.stop()
        fresh.playing(1)
        assertThat(row.reading).isEqualTo(AudioReading())
        assertThat(calls.toList()).isEqualTo(
            listOf("0 prepare ${audio.url}", "0 release", "1 prepare ${audio.url}", "1 play", "1 release"),
        )
    }

    @Test
    fun replacementReleasesFirstAndLateDisposalCannotStopItsSuccessor() {
        val second = checkNotNull(playback.bind(audio))
        row.play()
        drivers.single().events.run {
            ready()
            playing(1)
        }
        second.play()
        assertThat(row.reading).isEqualTo(AudioReading())
        row.dispose()
        row.play()
        drivers.first().events.failed()
        assertThat(second.reading.phase).isEqualTo(AudioPhase.Preparing)
        playback.dispose()
        playback.dispose()
        drivers.last().events.ready()
        second.play()
        assertThat(playback.bind(audio)).isNull()
        assertThat(second.reading).isEqualTo(AudioReading())
        assertThat(calls.toList()).isEqualTo(
            listOf("0 prepare ${audio.url}", "0 play", "0 release", "1 prepare ${audio.url}", "1 release"),
        )
    }

    @Test
    fun delayedPlayCannotAcknowledgeResumeAndOldSamplesCannotUndoSeek() {
        row.play()
        val events = drivers.single().events
        events.ready()
        events.playing(1)
        events.timeline(1, 1, 20, 100.0, true)
        row.pause()
        events.paused(2)
        row.play()
        events.playing(1)
        assertThat(row.reading.phase).isEqualTo(AudioPhase.Starting)
        events.playing(3)
        row.seek(50)
        events.timeline(3, 200, 25, 100.0, true)
        assertThat(row.reading.positionMs).isEqualTo(20L)
        events.timeline(4, 2, 51, 100.0, true)
        events.timeline(4, 1, 50, 100.0, true)
        events.timeline(4, 2, 52, 100.0, true)
        events.ended(3)
        assertThat(row.reading).isEqualTo(AudioReading(AudioPhase.Playing, 51, 100, true))
    }

    @Test
    fun replacementDuringPrepareAndStartInvalidatesQueuedCallbacks() {
        row.play()
        val second = checkNotNull(playback.bind(audio))
        val third = checkNotNull(playback.bind(audio))
        second.play()
        drivers[0].events.ready()
        drivers[1].events.ready()
        third.play()
        drivers[1].events.playing(1)
        assertThat(second.reading).isEqualTo(AudioReading())
        assertThat(third.reading.phase).isEqualTo(AudioPhase.Preparing)
        assertThat(calls.toList()).isEqualTo(
            listOf("0 prepare ${audio.url}", "0 release", "1 prepare ${audio.url}", "1 play", "1 release", "2 prepare ${audio.url}"),
        )
    }

    @Test
    fun disposalWhilePausingIgnoresReentrantReleaseAndDelayedPause() {
        row.play()
        val events = drivers.single().events
        events.ready()
        events.playing(1)
        row.pause()
        playback.dispose()
        events.paused(2)
        events.timeline(2, 1, 25, 40.0, true)
        row.play()
        assertThat(row.reading).isEqualTo(AudioReading())
        assertThat(calls.toList()).isEqualTo(listOf("0 prepare ${audio.url}", "0 play", "0 pause", "0 release"))
    }

    @Test
    fun releaseFailureBlocksAllSuccessorsEvenWithReentrantCommands() {
        for (throws in listOf(false, true)) {
            var count = 0
            lateinit var next: AudioPlayback.Binding
            val session = AudioPlayback {
                count++
                object : AudioDriver by Fake(count) {
                    override fun release(): Boolean {
                        next.play()
                        if (throws) error("release")
                        return false
                    }
                }
            }
            val first = checkNotNull(session.bind(audio))
            next = checkNotNull(session.bind(audio))
            first.play()
            next.play()
            next.play()
            assertThat(session.blocked).isEqualTo(true)
            assertThat(first.reading.phase).isEqualTo(AudioPhase.Blocked)
            assertThat(count).isEqualTo(1)
        }
    }

    @Test
    fun thrownFactoryAndCommandErrorsDoNotEscape() {
        val fake = Fake(1)
        var count = 0
        val session = AudioPlayback {
            if (++count == 1) error("factory")
            object : AudioDriver by fake {
                override fun play(command: Long) = error("start")
            }
        }
        val binding = checkNotNull(session.bind(audio))
        binding.play()
        assertThat(binding.reading.phase).isEqualTo(AudioPhase.Failed)
        binding.play()
        fake.events.ready()
        assertThat(binding.reading.phase).isEqualTo(AudioPhase.Failed)
        assertThat(calls.last()).isEqualTo("1 release")
    }

    private inner class Fake(private val id: Int) : AudioDriver {
        lateinit var events: AudioDriver.Events

        override fun prepare(url: String, events: AudioDriver.Events) {
            calls.add("$id prepare $url")
            this.events = events
        }

        override fun play(command: Long) { calls.add("$id play") }
        override fun pause(command: Long) { calls.add("$id pause") }
        override fun seek(milliseconds: Long, command: Long) { calls.add("$id seek $milliseconds") }
        override fun release(): Boolean {
            calls.add("$id release")
            events.failed()
            return true
        }
    }
}

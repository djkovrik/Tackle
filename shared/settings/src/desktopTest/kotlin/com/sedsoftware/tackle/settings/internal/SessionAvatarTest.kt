package com.sedsoftware.tackle.settings.internal

import assertk.assertThat
import assertk.assertions.isEqualTo
import com.russhwolf.settings.MapSettings
import com.russhwolf.settings.Settings
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
import kotlin.test.Test
import kotlin.test.assertTrue

class SessionAvatarTest {
    @Test
    fun changingIdentityDuringPublicationSerializesWithAvatarWrite() {
        val writing = CountDownLatch(1)
        val release = CountDownLatch(1)
        val switching = CountDownLatch(1)
        val delegate = MapSettings()
        val storage = object : Settings by delegate {
            override fun putString(key: String, value: String) {
                if (value == "avatar-A") {
                    writing.countDown()
                    check(release.await(TIMEOUT, TimeUnit.SECONDS))
                }
                delegate.putString(key, value)
            }
        }
        val settings = TackleSettingsInternal(storage)
        settings.token = "A"
        val initial = settings.sessionRevision.value
        val previous = thread { settings.cacheAvatar(initial, "avatar-A") }
        assertTrue(writing.await(TIMEOUT, TimeUnit.SECONDS))
        val replacement = thread {
            switching.countDown()
            settings.token = "B"
            settings.ownAvatar = "avatar-B"
        }
        try {
            assertTrue(switching.await(TIMEOUT, TimeUnit.SECONDS))
            val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(TIMEOUT)
            while (replacement.isAlive && replacement.state != Thread.State.BLOCKED && System.nanoTime() < deadline) {
                Thread.yield()
            }
            assertThat(replacement.state).isEqualTo(Thread.State.BLOCKED)
        } finally {
            release.countDown()
            previous.join()
            replacement.join()
        }
        assertThat(settings.ownAvatar).isEqualTo("avatar-B")
        settings.token = "A"
        settings.cacheAvatar(initial, "stale")
        assertThat(settings.ownAvatar).isEqualTo("avatar-B")
    }

    private companion object {
        const val TIMEOUT = 5L
    }
}

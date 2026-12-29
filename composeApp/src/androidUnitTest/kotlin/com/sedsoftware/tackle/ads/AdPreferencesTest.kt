@file:OptIn(kotlin.time.ExperimentalTime::class)

package com.sedsoftware.tackle.ads

import com.russhwolf.settings.MapSettings
import com.sedsoftware.tackle.domain.api.PrivacyRegionApi
import com.sedsoftware.tackle.domain.model.PrivacyRegion
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Instant

class AdPreferencesTest {
    private val storage = MapSettings()
    private var now = Instant.parse("2026-12-20T00:00:00Z")
    private var requests = 0
    private var response: () -> PrivacyRegion? = { PrivacyRegion(true, "v1", now + 72.hours) }

    private fun preferences() = AdPreferences(
        storage,
        PrivacyRegionApi {
            requests++
            response()
        },
    ) { now }

    @Test
    fun coldStartsAndDisplayTimeSurviveRecreation() {
        assertEquals(listOf(0, 1, 2, 3, 3), List(5) { preferences().countStart() })
        assertEquals(0L, preferences().lastShown)
        val displayedAt = now.toEpochMilliseconds()
        preferences().shown()
        now += 1.hours
        assertEquals(displayedAt, preferences().lastShown)
    }

    @Test
    fun freshRegionAndDecisionSurviveRestartAndRefreshAtExactExpiry() = runBlocking {
        assertEquals(Decision.ASK, preferences().resolve())
        preferences().choose("v1", true)
        now += 72.hours - 1.milliseconds
        assertEquals(Decision.LOAD_WITH_CONSENT, preferences().resolve())
        assertEquals(1, requests)
        now += 1.milliseconds
        assertNull(preferences().cached())
        assertEquals(Decision.LOAD_WITH_CONSENT, preferences().resolve())
        preferences().choose("v1", false)
        assertEquals(Decision.BLOCK, preferences().resolve())
        assertEquals(2, requests)
    }

    @Test
    fun shorterServerLifetimeAndPolicyChangeRequireNewChoice() = runBlocking {
        response = { PrivacyRegion(true, "v1", now + 1.hours) }
        assertEquals(Decision.ASK, preferences().resolve())
        preferences().choose("v1", true)
        response = { PrivacyRegion(true, "v2", now + 72.hours) }
        now += 1.hours
        assertEquals(Decision.ASK, preferences().resolve())
        assertEquals("v2", preferences().cached()?.policyVersion)
        assertEquals(2, requests)
    }

    @Test
    fun clockRollbackCannotExtendCachedLifetimeBeyondThreeDays() = runBlocking {
        assertEquals(Decision.ASK, preferences().resolve())
        now -= 1.milliseconds
        assertNull(preferences().cached())
        response = { PrivacyRegion(false, "v2", now + 72.hours) }
        assertEquals(Decision.LOAD, preferences().resolve())
        assertEquals(Decision.LOAD, preferences().resolve())
        assertEquals(2, requests)
    }

    @Test
    fun failuresAreNeverCachedOrAllowedToOverrideDecline() = runBlocking {
        response = { null }
        assertEquals(Decision.LOAD, preferences().resolve())
        assertNull(preferences().cached())
        response = { throw IllegalArgumentException("Malformed response") }
        assertEquals(Decision.LOAD, preferences().resolve())
        assertNull(preferences().cached())
        response = { PrivacyRegion(true, "v1", now + 72.hours) }
        assertEquals(Decision.ASK, preferences().resolve())
        preferences().choose("v1", false)
        now += 72.hours
        response = { null }
        assertEquals(Decision.BLOCK, preferences().resolve())
        response = { throw IllegalArgumentException("Redirect") }
        assertEquals(Decision.BLOCK, preferences().resolve())
        assertNull(preferences().cached())
        assertEquals(5, requests)
    }

    @Test
    fun cancellationNeverFallsBackToLoadingAnAd() = runBlocking {
        response = { throw CancellationException("Launch ended") }
        assertFailsWith<CancellationException> { preferences().resolve() }
        assertNull(preferences().cached())
    }
}

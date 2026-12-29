@file:OptIn(kotlin.time.ExperimentalTime::class)

package com.sedsoftware.tackle.ads

import com.russhwolf.settings.Settings
import com.sedsoftware.tackle.domain.api.PrivacyRegionApi
import com.sedsoftware.tackle.domain.model.PrivacyRegion
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlin.time.Clock
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant

internal class AdPreferences(
    private val store: Settings,
    private val api: PrivacyRegionApi,
    private val now: () -> Instant = { Clock.System.now() },
) {
    fun countStart(): Int = store.getInt("starts", 0).also {
        if (it < 3) store.putInt("starts", it + 1)
    }

    val lastShown get() = store.getLong("shown", 0L)

    fun shown() = store.putLong("shown", now().toEpochMilliseconds())

    fun cached(): PrivacyRegion? {
        if (store.getInt("schema", 0) != 1) return null
        val expiry = Instant.fromEpochMilliseconds(store.getLong("expiry", 0L))
        val current = now()
        if (expiry <= current || expiry > current + 72.hours) return null
        return PrivacyRegion(
            consentRequired = store.getBooleanOrNull("required") ?: return null,
            policyVersion = store.getStringOrNull("policy") ?: return null,
            expiresAt = expiry,
        )
    }

    suspend fun resolve(): Decision {
        val region = cached() ?: try {
            api.fetch()
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // Tackle permits a request without consent on any endpoint error. Never cache failures.
            currentCoroutineContext().ensureActive()
            null
        }?.also {
            store.remove("schema")
            store.putBoolean("required", it.consentRequired)
            store.putString("policy", it.policyVersion)
            store.putLong("expiry", it.expiresAt.toEpochMilliseconds())
            store.putInt("schema", it.schemaVersion)
        }
        return decide(region?.consentRequired, region?.policyVersion,
            store.getStringOrNull("choicePolicy"), store.getBooleanOrNull("accepted"))
    }

    fun choose(policy: String, accepted: Boolean) {
        store.putBoolean("accepted", accepted)
        store.putString("choicePolicy", policy)
    }
}

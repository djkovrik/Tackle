@file:OptIn(kotlin.time.ExperimentalTime::class)

package com.sedsoftware.tackle.domain.model

import kotlin.time.Instant

data class PrivacyRegion(
    val consentRequired: Boolean,
    val policyVersion: String,
    val expiresAt: Instant,
    val schemaVersion: Int = 1,
)

package com.sedsoftware.tackle.ads

import kotlin.test.Test
import kotlin.test.assertEquals

class AdConsentTest {
    @Test
    fun withdrawalOnlyUpdatesAnAlreadyConsentedSdk() {
        val changes = mutableListOf<Boolean>()
        val sdk = SdkConsent { changes += it }
        sdk.withdraw()
        assertEquals(emptyList(), changes)
        sdk.configure(true)
        sdk.withdraw()
        sdk.withdraw()
        assertEquals(listOf(true, false), changes)
    }

    @Test
    fun protectedRegionNeedsChoiceForCurrentPolicy() {
        assertEquals(Decision.ASK, decide(true, "v2", null, null))
        assertEquals(Decision.ASK, decide(true, "v2", "v2", null))
        for (previous in listOf(true, false)) {
            assertEquals(Decision.ASK, decide(true, "v2", "v1", previous))
        }
        assertEquals(Decision.BLOCK, decide(true, "v2", "v2", false))
        assertEquals(Decision.LOAD_WITH_CONSENT, decide(true, "v2", "v2", true))
    }

    @Test
    fun unrestrictedRegionLoadsWithoutInferringConsentFromPastChoice() {
        assertEquals(Decision.LOAD, decide(false, "v2", null, null))
        for (previous in listOf(true, false)) {
            assertEquals(Decision.LOAD, decide(false, "v2", "v1", previous))
        }
    }

    @Test
    fun failedRegionCheckAllowsAdsWithoutConsentUnlessUserDeclined() {
        assertEquals(Decision.LOAD, decide(null, null, null, null))
        assertEquals(Decision.LOAD, decide(null, null, "v1", true))
        assertEquals(Decision.BLOCK, decide(null, null, "v1", false))
    }
}

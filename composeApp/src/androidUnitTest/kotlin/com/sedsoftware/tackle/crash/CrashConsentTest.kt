package com.sedsoftware.tackle.crash

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CrashConsentTest {
    @Test
    fun deviceDeletionConsumesPendingOrLateConsentWithoutSending() {
        for (alreadyChecked in listOf(false, true)) {
            val reports = FakeReports()
            val consent = CrashConsent(reports)
            if (alreadyChecked) reports.result(true)
            consent.suppressForDeletion()
            reports.result(true)
            consent.send()
            consent.discardForDeletion()
            assertFalse(consent.pending.value)
            assertEquals(listOf("check", "delete"), reports.calls)
        }
    }

    @Test
    fun unavailableReportsNeverOfferConsent() {
        val consent = CrashConsent(null)
        consent.send()
        consent.delete()
        assertFalse(consent.pending.value)
    }

    @Test
    fun actionsBeforeCheckAreNotQueuedAndPositiveResultWaitsForConsent() {
        val reports = FakeReports()
        val consent = CrashConsent(reports)
        assertFalse(consent.pending.value)
        consent.send()
        consent.delete()
        reports.result(true)
        reports.result(false)
        assertTrue(consent.pending.value)
        assertEquals(listOf("check"), reports.calls)
    }

    @Test
    fun emptyCheckCannotBeReopenedByDuplicateResult() {
        val reports = FakeReports()
        val consent = CrashConsent(reports)
        reports.result(false)
        reports.result(true)
        assertFalse(consent.pending.value)
        consent.send()
        consent.delete()
        assertEquals(listOf("check"), reports.calls)
    }

    @Test
    fun sendConsumesConsentBeforeCallingSdkAndDoesNotAuthorizeFutureReports() {
        val reports = FakeReports()
        val consent = CrashConsent(reports)
        reports.result(true)
        reports.onSend = consent::delete
        consent.send()
        reports.result(true)
        consent.send()
        consent.delete()
        assertFalse(consent.pending.value)
        assertEquals(listOf("check", "send"), reports.calls)

        val restarted = CrashConsent(reports)
        reports.result(true)
        assertTrue(restarted.pending.value)
        assertEquals(listOf("check", "send", "check"), reports.calls)
    }

    @Test
    fun declineDeletesOnceAndStaleApprovalCannotSend() {
        val reports = FakeReports()
        val consent = CrashConsent(reports)
        reports.result(true)
        val oldApproval = consent::send
        consent.delete()
        reports.result(true)
        oldApproval()
        consent.delete()
        assertFalse(consent.pending.value)
        assertEquals(listOf("check", "delete"), reports.calls)
    }

    private class FakeReports : CrashReports {
        val calls = mutableListOf<String>()
        lateinit var result: (Boolean) -> Unit
        var onSend: () -> Unit = {}

        override fun check(onResult: (Boolean) -> Unit) {
            calls.add("check")
            result = onResult
        }

        override fun send() {
            calls.add("send")
            onSend()
        }

        override fun delete() {
            calls.add("delete")
        }
    }
}

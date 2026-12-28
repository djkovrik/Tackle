package com.sedsoftware.tackle

import java.io.IOException
import java.net.URI
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class DesktopLinkTest {
    @Test
    fun mailUsesTheMailHandlerAndReportsMissingClientWithoutBrowserFallback() {
        val mail = URI.create("mailto:info@example.org?subject=Test%20subject")
        val web = URI.create("https://example.org/settings/delete")
        val sent = mutableListOf<URI>()
        val browsed = mutableListOf<URI>()
        launchUri(mail, { sent.add(it) }, { browsed.add(it) })
        launchUri(web, { sent.add(it) }, { browsed.add(it) })
        assertFailsWith<IOException> {
            launchUri(mail, { throw IOException("No handler") }, { browsed.add(it) })
        }
        assertEquals(listOf(mail), sent)
        assertEquals(listOf(web), browsed)
    }
}

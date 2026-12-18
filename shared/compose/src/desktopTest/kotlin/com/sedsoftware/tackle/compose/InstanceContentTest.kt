package com.sedsoftware.tackle.compose

import com.sedsoftware.tackle.compose.ui.instance.documentHost
import com.sedsoftware.tackle.compose.ui.instance.instanceText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class InstanceContentTest {
    @Test
    fun paragraphsHeadingsAndItemsRemainReadable() {
        val html = "<h2 id='data'>Data &amp; privacy</h2><ul><li>Posts</li><li><strong>Profile</strong></li></ul>" +
            "<h3>Changes</h3><p>Check back soon.</p><p>Thank you!</p>"
        assertEquals("Data & privacy\n• Posts\n• Profile\nChanges\n\nCheck back soon.\n\nThank you!", instanceText(html))
        assertEquals("", instanceText("<p> <br></p>"))
    }

    @Test
    fun browserActionIdentifiesTheDestinationAndRejectsUnsafeLinks() {
        assertEquals("docs.example:8443", documentHost("https://docs.example:8443/terms?lang=en#privacy"))
        assertEquals("books.example", documentHost("https://books.example"))
        listOf(
            "http://docs.example", "javascript:alert(1)", "intent://docs.example", "//docs.example",
            "https://books.example@evil.example", "https://evil.example\\@books.example",
            "https://docs.example:99999", "https:///terms", "https://docs.example/a\nb",
        ).forEach { assertNull(documentHost(it)) }
    }
}

@file:OptIn(androidx.compose.ui.test.ExperimentalTestApi::class)

package com.sedsoftware.tackle.compose

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.runSkikoComposeUiTest
import com.sedsoftware.tackle.auth.integration.AuthComponentPreview
import com.sedsoftware.tackle.compose.theme.TackleTheme
import com.sedsoftware.tackle.compose.ui.auth.AuthContent
import com.sedsoftware.tackle.root.PrivacyLinks
import kotlin.test.Test
import kotlin.test.assertEquals

class PrivacyDocumentsTest {
    @Test
    fun documentsBeforeSignInUsePublicUrlsAndRecoverFromMissingBrowser() = runSkikoComposeUiTest {
        val opened = mutableListOf<String>()
        val handler = object : UriHandler {
            override fun openUri(uri: String) {
                opened += uri
                if (uri == PrivacyLinks.POLICY) error("No browser")
            }
        }
        val auth = AuthComponentPreview()
        setContent {
            CompositionLocalProvider(LocalInspectionMode provides true, LocalUriHandler provides handler) {
                TackleTheme(systemIsDark = false) { AuthContent(auth) }
            }
        }
        onNodeWithTag("privacy.policy").performScrollTo().performClick()
        onNodeWithText("info@sedsoftware.com", substring = true).performScrollTo().assertIsDisplayed()
        onNodeWithTag("privacy.deletion").performScrollTo().performClick()
        onNodeWithText("info@sedsoftware.com", substring = true).assertDoesNotExist()
        assertEquals(listOf(PrivacyLinks.POLICY, PrivacyLinks.DELETION), opened)
    }
}

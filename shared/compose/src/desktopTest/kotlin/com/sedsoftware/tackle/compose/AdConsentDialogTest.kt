package com.sedsoftware.tackle.compose

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.runComposeUiTest
import com.sedsoftware.tackle.compose.preview.PrivacyScene
import com.sedsoftware.tackle.compose.theme.TackleTheme
import com.sedsoftware.tackle.compose.ui.preferences.AdConsentDialog
import com.sedsoftware.tackle.compose.ui.preferences.LocalAdConsent
import com.sedsoftware.tackle.root.PrivacyLinks
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class AdConsentDialogTest {
    @Test
    fun policyAndDismissalNeverApproveAds() = runComposeUiTest {
        val actions = mutableListOf<String>()
        val handler = object : UriHandler {
            override fun openUri(uri: String) {
                actions += uri
            }
        }
        setContent {
            CompositionLocalProvider(LocalUriHandler provides handler) {
                TackleTheme { AdConsentDialog({ actions += "allow" }, { actions += "decline" }, { actions += "dismiss" }) }
            }
        }
        val decline = onNodeWithTag("ads.decline").assertIsFocused()
        onNodeWithTag("ads.policy").performScrollTo().performClick()
        decline.performKeyInput { pressKey(Key.Escape) }
        assertEquals(listOf(PrivacyLinks.POLICY, "dismiss"), actions)
    }

    @Test
    fun bothChoicesAreDirectActions() = runComposeUiTest {
        val choices = mutableListOf<Boolean>()
        setContent {
            TackleTheme { AdConsentDialog({ choices += true }, { choices += false }, { error("Unexpected dismissal") }) }
        }
        onNodeWithTag("ads.decline").performClick()
        assertEquals(listOf(false), choices)
        onNodeWithTag("ads.allow").performClick()
        assertEquals(listOf(false, true), choices)
    }

    @Test
    fun settingsEntryFollowsHostAvailability() = runComposeUiTest {
        var opened = 0
        val entry = mutableStateOf<(() -> Unit)?>(null)
        setContent {
            CompositionLocalProvider(LocalAdConsent provides entry.value) {
                TackleTheme { PrivacyScene() }
            }
        }
        val row = onNodeWithTag("privacy.ads")
        row.assertDoesNotExist()
        runOnIdle { entry.value = { opened++ } }
        row.performScrollTo().performClick()
        assertEquals(1, opened)
        runOnIdle { entry.value = null }
        row.assertDoesNotExist()
    }
}

@file:Suppress("MagicNumber")
@file:OptIn(androidx.compose.ui.test.ExperimentalTestApi::class)

package com.sedsoftware.tackle.compose

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.requestFocus
import com.sedsoftware.tackle.domain.model.Instance
import com.sedsoftware.tackle.domain.model.ProfileField
import com.sedsoftware.tackle.domain.model.ProfileUpdate
import com.sedsoftware.tackle.main.MainComponent
import com.sedsoftware.tackle.root.RootComponent
import com.sedsoftware.tackle.root.WindowClose
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.flow

class ProfileDiscoveryNavigationTest : ProfileEditorFixture() {
    private var level: Int? = null
    private var missing = false
    private var legacy: String? = null

    override fun cachedInstances(instance: Instance) = flow {
        val release = legacy
        val version = level ?: instance.config.mastodonApiVersion
        if (!missing) {
            emit(
                if (release == null) instance.copy(config = instance.config.copy(mastodonApiVersion = version))
                else instance.copy(version = release, config = instance.config.copy(mastodonApiVersion = null))
            )
        }
    }

    @Test
    fun serverUpgradeRequiresNewConsentBeforeSaveOrRetry() {
        for (retry in listOf(false, true)) {
            patches.clear()
            server = server.copy(discoverable = false)
            level = 9
            reject = retry
            mounted(version = 9) { root ->
                val editor = open(root)
                val save = onNodeWithTag("editor.save")
                onNodeWithTag("editor.discovery").performScrollTo().performClick()
                onNodeWithTag("editor.discovery.collections").assertDoesNotExist()
                if (retry) save.performClick()
                val previous = if (retry) onNodeWithText("Retry") else save
                val stale = previous.action()
                runOnIdle {
                    level = 10
                    reject = false
                }
                previous.performClick()
                onNodeWithTag("editor.feedback").assertIsDisplayed()
                onNodeWithTag("editor.discovery.collections").performScrollTo().assertIsDisplayed()
                onNodeWithTag("editor.discovery").assertIsOn()
                val before = if (retry) 1 else 0
                runOnIdle {
                    stale()
                    assertEquals(before, patches.size)
                    assertTrue(editor.model.value.dirty && editor.model.value.reviewCollections)
                }
                save.performClick()
                runOnIdle {
                    assertEquals(List(before + 1) { ProfileUpdate(discoverable = true) }, patches)
                    assertFalse(editor.model.value.dirty || editor.model.value.reviewCollections)
                }
            }
        }
    }

    @Test
    fun malformedVersionsDoNotAuthorizeDiscoveryOrBlockBio() {
        for (release in listOf("2.6unknown", "2.7unknown")) {
            legacy = release
            patches.clear()
            mounted { root ->
                val editor = open(root)
                onNodeWithTag("editor.discovery").assertIsNotEnabled()
                runOnIdle { assertNull(editor.model.value.supportsDiscovery) }
                onNodeWithTag("editor.bio").performScrollTo().performTextReplacement("Bio")
                onNodeWithTag("editor.save").performClick()
                runOnIdle { assertEquals(listOf(ProfileUpdate(note = "Bio")), patches) }
            }
        }
    }

    @Test
    fun pendingDiscoveryWriteBlocksRepeatCloseAndPush() = mounted(version = 10) { root ->
        val editor = open(root)
        val save = onNodeWithTag("editor.save")
        val toggle = onNodeWithTag("editor.discovery")
        toggle.performScrollTo().performClick()
        val stale = save.action()
        val response = kotlinx.coroutines.CompletableDeferred<Unit>()
        writeReply = response
        save.performClick()
        toggle.assertIsNotEnabled()
        onNodeWithTag("editor.discovery.undo").assertIsNotEnabled()
        runOnIdle {
            stale()
            editor.onSave()
            editor.onClose()
            root.openPushNotifications { true }
            root.windowClose.request { error("Window closed while writing") }
            assertEquals(WindowClose.Prompt.Saving, root.windowClose.prompt.value)
            assertTrue(editor.model.value.open && editor.model.value.saving)
            assertEquals(listOf(ProfileUpdate(discoverable = false)), patches)
            response.complete(Unit)
        }
        toggle.assertIsOn()
        runOnIdle {
            assertFalse(editor.model.value.saving)
            assertEquals(1, patches.size)
        }
    }

    @Test
    fun discoveryAloneProtectsWindowCloseAndDefersPushUntilEditorCloses() = mounted(version = 10) { root ->
        val editor = open(root)
        val toggle = onNodeWithTag("editor.discovery")
        toggle.performScrollTo().performClick()
        val main = runOnIdle { (root.childStack.value.active.instance as RootComponent.Child.Main).component }
        runOnIdle {
            assertTrue(editor.model.value.dirty)
            root.windowClose.request { error("A pending choice must not exit the window") }
            val prompt = root.windowClose.prompt.value as WindowClose.Prompt.Confirm
            assertEquals(setOf(WindowClose.Form.Profile), prompt.forms)
            prompt.stay()
            root.openPushNotifications { true }
            assertTrue(main.childStack.value.active.instance is MainComponent.Child.ProfileTab)
        }
        toggle.assertIsOff()
        onNodeWithTag("editor.discovery.undo").performScrollTo().performClick()
        runOnIdle {
            assertFalse(editor.model.value.dirty)
            assertTrue(main.childStack.value.active.instance is MainComponent.Child.ProfileTab)
        }
        onNodeWithTag("editor.close").performClick()
        runOnIdle {
            assertTrue(main.childStack.value.active.instance is MainComponent.Child.NotificationsTab)
            assertTrue(patches.isEmpty())
        }
    }

    @Test
    fun unknownCanBeRestoredWithoutDroppingBioOrOrderedFields() {
        for (ru in listOf(false, true)) for (dark in listOf(false, true)) {
            patches.clear()
            server = server.copy(discoverable = null)
            val locale = if (ru) Locale.forLanguageTag("ru") else Locale.ENGLISH
            mounted(sheet = true, locale = locale, dark = dark, version = 10) { root ->
                val editor = open(root, ru)
                onNodeWithTag("editor.bio").performScrollTo().performTextReplacement("Draft")
                onNodeWithTag("editor.field.0.edit").performScrollTo().performClick()
                onNodeWithTag("editor.field.0.value").performScrollTo().performTextReplacement("Leeds")
                val fields = listOf(ProfileField("City", "Leeds"), server.fields.last())
                val on = onNodeWithTag("editor.discovery.on")
                val off = onNodeWithTag("editor.discovery.off")
                onNodeWithTag("editor.discovery.collections").performScrollTo().assertIsDisplayed()
                onNodeWithTag("editor.discovery").assertDoesNotExist()
                val stale = off.action()
                on.performScrollTo().requestFocus().key(Key.Enter)
                val toggle = onNodeWithTag("editor.discovery")
                toggle.assertIsFocused().assertIsOn().key(Key.Escape)
                onNodeWithText(if (ru) "Отмена" else "Cancel").assertIsFocused().key(Key.Enter)
                toggle.assertIsFocused().assertIsOn()
                onNodeWithTag("editor.discovery.undo").performScrollTo().performClick()
                on.assertIsFocused()
                runOnIdle {
                    stale()
                    assertEquals(server.copy(note = "Draft", fields = fields), editor.model.value.profile)
                    assertTrue(patches.isEmpty())
                }
                onNodeWithTag("editor.save").performClick()
                runOnIdle { assertEquals(listOf(ProfileUpdate(note = "Draft", fields = fields)), patches) }
            }
        }
    }

    @Test
    fun explicitValuesAndKnownReversalsUseOnlySharedSaveAndAdoptNormalizedResponse() {
        for (target in listOf(false, true)) for (initial in listOf(null, !target)) {
            patches.clear()
            server = server.copy(discoverable = initial)
            mounted(version = 9) { root ->
                val editor = open(root)
                onNodeWithTag("editor.discovery.collections").assertDoesNotExist()
                val toggle = onNodeWithTag("editor.discovery")
                if (initial == null) {
                    onNodeWithTag(if (target) "editor.discovery.on" else "editor.discovery.off").performScrollTo().performClick()
                } else {
                    toggle.performScrollTo().performClick()
                    onNodeWithTag("editor.discovery.undo").performScrollTo().performClick()
                    onNodeWithTag("editor.save").assertIsNotEnabled()
                    toggle.performScrollTo().performClick().performClick()
                    onNodeWithTag("editor.save").assertIsNotEnabled()
                    toggle.performClick()
                }
                if (target) toggle.assertIsOn() else toggle.assertIsOff()
                runOnIdle {
                    assertTrue(patches.isEmpty())
                    assertTrue(editor.model.value.dirty)
                    server = server.copy(discoverable = !target)
                }
                onNodeWithTag("editor.save").performClick()
                runOnIdle {
                    assertEquals(listOf(ProfileUpdate(discoverable = target)), patches)
                    assertEquals(server, editor.model.value.profile)
                    assertEquals(!target, editor.model.value.originalDiscovery)
                    assertFalse(editor.model.value.dirty)
                }
                onNodeWithTag("editor.discovery.undo").assertDoesNotExist()
            }
        }
    }

    @Test
    fun missingCacheThenLegacySupportAreDistinctAndUnsupportedValuesStayUntouched() = mounted(version = 10) { root ->
        missing = true
        val editor = open(root)
        val toggle = onNodeWithTag("editor.discovery")
        toggle.assertIsOn().assertIsNotEnabled()
        onNodeWithTag("editor.discovery.collections").assertDoesNotExist()
        runOnIdle {
            assertNull(editor.model.value.supportsDiscovery)
            missing = false
            legacy = "2.6.5"
        }
        onNodeWithTag("editor.close").performClick()
        onNodeWithTag("profile.edit").performScrollTo().performClick()
        toggle.assertIsOn().assertIsNotEnabled()
        runOnIdle {
            assertEquals(false, editor.model.value.supportsDiscovery)
            editor.onChange(server.copy(discoverable = false, note = "Only bio"))
            assertEquals(server.copy(note = "Only bio"), editor.model.value.profile)
        }
        onNodeWithTag("editor.save").performClick()
        runOnIdle {
            assertEquals(listOf(ProfileUpdate(note = "Only bio")), patches)
            legacy = "2.7.0"
        }
        onNodeWithTag("editor.close").performClick()
        onNodeWithTag("profile.edit").performScrollTo().performClick()
        toggle.performScrollTo().performClick()
        onNodeWithTag("editor.discovery.collections").assertDoesNotExist()
        runOnIdle { missing = true }
        onNodeWithTag("editor.save").performClick()
        runOnIdle {
            assertEquals(1, patches.size)
            assertTrue(editor.model.value.failed)
            assertEquals(false, editor.model.value.profile?.discoverable)
            missing = false
        }
        onNodeWithText("Retry").performClick()
        runOnIdle { assertEquals(ProfileUpdate(discoverable = false), patches.single { it.discoverable != null }) }
    }

    @Test
    fun readFailureAndTokenRoundTripRejectCapturedCallbacks() = mounted { root ->
        val editor = open(root)
        val toggle = onNodeWithTag("editor.discovery")
        val before = toggle.action()
        toggle.performScrollTo().performClick()
        val undo = onNodeWithTag("editor.discovery.undo").action()
        val save = onNodeWithTag("editor.save").action()
        failRead = true
        onNodeWithTag("editor.save").performClick()
        toggle.assertIsOff().assertIsNotEnabled()
        onNodeWithTag("editor.discovery.undo").assertIsNotEnabled()
        runOnIdle {
            undo()
            save()
            assertEquals(false, editor.model.value.profile?.discoverable)
            val token = account.token
            account.token = "other"
            account.token = token
            before()
            undo()
            save()
            editor.onRetry()
            assertFalse(editor.model.value.open)
            assertNull(editor.model.value.profile)
            assertEquals(listOf(ProfileUpdate(discoverable = false)), patches)
        }
    }
}

@file:Suppress("MagicNumber")
@file:OptIn(androidx.compose.ui.test.ExperimentalTestApi::class)

package com.sedsoftware.tackle.compose

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInputSelection
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.text.TextRange
import com.sedsoftware.tackle.domain.TackleException
import com.sedsoftware.tackle.domain.api.AuthorizedApi
import com.sedsoftware.tackle.domain.api.SessionRevisionSource
import com.sedsoftware.tackle.domain.api.TackleSettings
import com.sedsoftware.tackle.domain.model.Account
import com.sedsoftware.tackle.domain.model.EditableProfile
import com.sedsoftware.tackle.domain.model.Instance
import com.sedsoftware.tackle.domain.model.PlatformFileWrapper
import com.sedsoftware.tackle.domain.model.ProfileField
import com.sedsoftware.tackle.domain.model.ProfileImage
import com.sedsoftware.tackle.domain.model.ProfileUpdate
import com.sedsoftware.tackle.main.MainComponent
import com.sedsoftware.tackle.root.RootComponent
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow

class ProfileEditorNavigationTest : PostCommandsFixture() {
    private var server = EditableProfile(
        displayName = "Alex", note = "Original", discoverable = true, avatar = "avatar",
        fields = listOf(ProfileField("City", "York"), ProfileField("Site", "example.org")),
    )
    private var pending: CompletableDeferred<EditableProfile>? = null
    private var failRead = false
    private var reject = false
    private val patches = mutableListOf<ProfileUpdate>()
    private var reads = 0
    private var images = 0

    override fun testSettings(instance: Instance, own: Account): TackleSettings {
        val base = super.testSettings(instance, own)
        account = object : TackleSettings by base, SessionRevisionSource {
            override val sessionRevision = MutableStateFlow(0L)
            override var ownAvatar = ""
            override var token = base.token
                set(value) {
                    field = value
                    sessionRevision.value++
                }
        }
        return account
    }

    override fun authorizedApi(default: AuthorizedApi) = object : AuthorizedApi by super.authorizedApi(default) {
        override suspend fun getProfileLocked(mastodonApiVersion: Int?) = false

        override suspend fun getEditableProfile(mastodonApiVersion: Int?): EditableProfile {
            reads++
            check(!failRead)
            return pending?.await() ?: server
        }

        override suspend fun updateProfile(mastodonApiVersion: Int?, update: ProfileUpdate) {
            patches += update
            if (reject) throw TackleException.RemoteServerException(null, 422, "Invalid")
        }

        override suspend fun deleteProfileImage(image: ProfileImage) {
            images++
        }

        override suspend fun uploadProfileImage(mastodonApiVersion: Int?, image: ProfileImage, file: PlatformFileWrapper) {
            images++
        }
    }

    private fun ComposeUiTest.open(root: RootComponent, ru: Boolean = false) = run {
        onNodeWithContentDescription(if (ru) "Профиль" else "Profile").performClick()
        onNodeWithTag("profile.edit").performScrollTo().performClick()
        runOnIdle {
            val main = root.childStack.value.active.instance as RootComponent.Child.Main
            (main.component.childStack.value.active.instance as MainComponent.Child.ProfileTab).component.editor
        }
    }

    private fun ComposeUiTest.offset() =
        onNodeWithTag("editor.scroll").fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange].value()

    @Test
    fun committedValuesSurviveTwoFailedReadsAndNormalizedProfileBecomesBaseline() = mounted(sheet = true) { root ->
        val editor = open(root)
        val name = onNodeWithTag("editor.name")
        val bio = onNodeWithTag("editor.bio")
        name.performScrollTo().performTextReplacement("New name ")
        bio.performScrollTo().performTextReplacement("New bio")
        val submitted = server.copy(displayName = "New name ", note = "New bio")
        val response = CompletableDeferred<EditableProfile>()
        pending = response
        onNodeWithTag("editor.save").requestFocus()
        onNodeWithTag("editor.scroll").performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 110f) }
        val position = offset()
        onNodeWithTag("editor.save").key(Key.Enter)
        assertTrue(position > 0)
        fun checkForm() {
            name.assertTextContains(submitted.displayName)
            bio.assertTextContains(submitted.note)
            onNodeWithTag("editor.save").assertDoesNotExist()
            onNodeWithTag("editor.AVATAR").assertIsNotEnabled()
            runOnIdle {
                editor.onChange(server)
                editor.onSave()
                editor.onDelete(ProfileImage.AVATAR)
                val file = PlatformFileWrapper("photo.jpg", "jpg", "", "image/jpeg", 4L, "4 B") { ByteArray(4) }
                editor.onUploadWrapped(ProfileImage.HEADER, file)
                assertEquals(0, images)
                assertEquals(submitted, editor.model.value.profile)
                assertTrue(editor.model.value.readOnly)
                assertFalse(editor.model.value.dirty)
                assertEquals(listOf(ProfileUpdate(displayName = submitted.displayName, note = submitted.note)), patches)
            }
            assertEquals(position, offset())
        }
        checkForm()
        runOnIdle {
            pending = null
            failRead = true
            response.completeExceptionally(IllegalStateException("Readback failed"))
        }
        checkForm()
        val reload = onNodeWithText("Reload again")
        val old = reload.assertIsDisplayed().action()
        reload.performClick()
        checkForm()
        runOnIdle {
            old()
            assertEquals(3, reads)
            failRead = false
            server = submitted.copy(displayName = "Normalized", fields = listOf(ProfileField("City", "Leeds")))
        }
        reload.assertIsDisplayed().performClick()
        name.assertTextContains("Normalized")
        runOnIdle {
            assertEquals(4, reads)
            assertEquals(1, patches.size)
            assertEquals(server, editor.model.value.profile)
            assertFalse(editor.model.value.dirty)
        }
        bio.performScrollTo().performTextReplacement("Only this changed")
        onNodeWithTag("editor.save").performClick()
        runOnIdle {
            assertEquals(2, patches.size)
            assertEquals(ProfileUpdate(note = "Only this changed"), patches.last())
        }
    }

    @Test
    fun initialFailureHasNoDraftAndCommittedReadFailureClosesWithoutPrompt() = mounted { root ->
        failRead = true
        val editor = open(root)
        onNodeWithTag("editor.name").assertDoesNotExist()
        failRead = false
        onNodeWithText("Retry").performClick()
        onNodeWithTag("editor.name").performTextReplacement("New")
        failRead = true
        onNodeWithTag("editor.save").performClick()
        onNodeWithText("Reload again").assertIsDisplayed()
        for (tag in listOf("field.0.name", "field.0.value", "discovery")) {
            onNodeWithTag("editor.$tag").performScrollTo().assertIsDisplayed().assertIsNotEnabled()
        }
        onNodeWithTag("editor.close").performClick()
        onNodeWithTag("profile.edit").assertIsFocused()
        runOnIdle {
            assertFalse(editor.model.value.open)
            assertEquals(1, patches.size)
        }
    }

    @Test
    fun rejectedWriteCancelKeepsSelectionAndEditingInvalidatesOldRetry() {
        for (ru in listOf(false, true)) for (dark in listOf(false, true)) {
            reject = true
            patches.clear()
            val locale = if (ru) Locale.forLanguageTag("ru") else Locale.ENGLISH
            mounted(sheet = true, dark = dark, locale = locale) { root ->
                val editor = open(root, ru)
                val bio = onNodeWithTag("editor.bio")
                bio.performScrollTo().performTextReplacement("Earlier draft")
                onNodeWithTag("editor.save").performClick()
                val retry = onNodeWithText(if (ru) "Повторить" else "Retry")
                val stale = retry.assertIsDisplayed().action()
                onNodeWithTag("editor.save").assertDoesNotExist()
                bio.performScrollTo().requestFocus().performTextInputSelection(TextRange(1, 4))
                bio.key(Key.Escape)
                onNodeWithText(if (ru) "Отмена" else "Cancel").assertIsFocused().key(Key.Enter)
                bio.assertIsFocused().assert(SemanticsMatcher.expectValue(SemanticsProperties.TextSelectionRange, TextRange(1, 4)))
                bio.performTextReplacement("Corrected")
                retry.assertDoesNotExist()
                runOnIdle {
                    stale()
                    editor.onRetry()
                    assertEquals(1, patches.size)
                    assertEquals(server.copy(note = "Corrected"), editor.model.value.profile)
                }
                onNodeWithTag("editor.save").performClick()
                runOnIdle {
                    stale()
                    assertEquals(2, patches.size)
                    assertEquals(ProfileUpdate(note = "Corrected"), patches.last())
                }
            }
        }
    }

    @Test
    fun fieldEditsInOneFrameMergeAndRemovedRowCannotEditItsSuccessor() = mounted { root ->
        val editor = open(root)
        fun setText(path: String) = onNodeWithTag("editor.field.$path")
            .fetchSemanticsNode().config[SemanticsActions.SetText].action!!
        val first = setText("0.name")
        val second = setText("1.name")
        val value = setText("1.value")
        val remove = onNodeWithText("Remove field 1").action()
        val updated = ProfileField("Home", "Leeds")
        runOnIdle {
            first(AnnotatedString("Changed"))
            second(AnnotatedString(updated.name))
            value(AnnotatedString(updated.value))
            assertEquals(listOf(ProfileField("Changed", "York"), updated), editor.model.value.profile?.fields)
            remove()
            first(AnnotatedString("Stale"))
            assertEquals(listOf(updated), editor.model.value.profile?.fields)
        }
        onNodeWithTag("editor.save").performClick()
        runOnIdle { assertEquals(listOf(ProfileUpdate(fields = listOf(updated))), patches) }
    }

    @Test
    fun restoredTokenDoesNotReviveDelayedReadOrOldActions() = mounted { root ->
        val editor = open(root)
        onNodeWithTag("editor.name").performTextReplacement("Draft")
        val save = onNodeWithTag("editor.save").action()
        val response = CompletableDeferred<EditableProfile>()
        runOnIdle {
            pending = response
            save()
            val token = account.token
            account.token = "other"
            account.token = token
            response.complete(server.copy(avatarStatic = "late"))
            save()
            editor.onSave()
            editor.onRetry()
            assertFalse(editor.model.value.open)
            assertEquals("avatar", account.ownAvatar)
            assertEquals(1, patches.size)
            assertEquals(2, reads)
        }
        onNodeWithTag("editor.name").assertDoesNotExist()
    }
}

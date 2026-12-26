@file:Suppress("MagicNumber")
@file:OptIn(androidx.compose.ui.test.ExperimentalTestApi::class)

package com.sedsoftware.tackle.compose

import com.sedsoftware.tackle.compose.platform.profilePreview
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInputSelection
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.waitUntilExactlyOneExists
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextRange
import com.sedsoftware.tackle.compose.ui.profile.LocalProfileImagePicker
import com.sedsoftware.tackle.domain.TackleException
import com.sedsoftware.tackle.domain.api.AuthorizedApi
import com.sedsoftware.tackle.domain.api.SessionAvatarCache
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
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.util.Locale
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.withContext

abstract class ProfileEditorFixture : PostCommandsFixture() {
    protected var server = EditableProfile(
        displayName = "Alex", note = "Original", discoverable = true, avatar = "avatar",
        fields = listOf(ProfileField("City", "York"), ProfileField("Site", "example.org")),
    )
    protected var pending: CompletableDeferred<EditableProfile>? = null
    protected var failRead = false
    protected var writeReply: CompletableDeferred<Unit>? = null
    protected var reject = false
    protected val patches = mutableListOf<ProfileUpdate>()
    protected var reads = 0
    protected data class ImageWrite(val target: ProfileImage, val name: String? = null, val bytes: List<Byte>? = null)
    protected val imageWrites = mutableListOf<ImageWrite>()
    protected var imageReply: CompletableDeferred<Unit>? = null

    override fun cachedInstances(instance: Instance) = flowOf(
        instance.copy(config = instance.config.copy(accounts = Instance.Config.Accounts(maxProfileFields = 4))),
    )

    override fun testSettings(instance: Instance, own: Account): TackleSettings {
        val base = super.testSettings(instance, own)
        account = object : TackleSettings by base, SessionAvatarCache {
            override val sessionRevision = MutableStateFlow(0L)
            override var ownAvatar = ""
            override fun cacheAvatar(revision: Long, url: String) {
                if (sessionRevision.value == revision) ownAvatar = url
            }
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
            writeReply?.await()
            if (reject) throw TackleException.RemoteServerException(null, 422, "Invalid")
        }

        override suspend fun deleteProfileImage(image: ProfileImage) {
            imageWrites += ImageWrite(image)
            imageReply?.await()
        }

        override suspend fun uploadProfileImage(mastodonApiVersion: Int?, image: ProfileImage, file: PlatformFileWrapper) {
            imageWrites += ImageWrite(image, file.name, file.readBytes().toList())
            imageReply?.await()
        }
    }

    protected fun ComposeUiTest.open(root: RootComponent, ru: Boolean = false) = run {
        onNodeWithContentDescription(if (ru) "Профиль" else "Profile").performClick()
        onNodeWithTag("profile.edit").performScrollTo().performClick()
        runOnIdle {
            val main = root.childStack.value.active.instance as RootComponent.Child.Main
            (main.component.childStack.value.active.instance as MainComponent.Child.ProfileTab).component.editor
        }
    }
}

class ProfileEditorNavigationTest : ProfileEditorFixture() {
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
                assertTrue(imageWrites.isEmpty())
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
        onNodeWithTag("editor.field.0.edit").performScrollTo().performClick()
        onNodeWithTag("editor.name").performScrollTo().performTextReplacement("New")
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
        onNodeWithTag("editor.field.0.edit").performScrollTo().performClick()
        val first = setText("0.name")
        runOnIdle { first(AnnotatedString("Changed")) }
        onNodeWithTag("editor.field.1.edit").performScrollTo().performClick()
        val second = setText("1.name")
        val value = setText("1.value")
        val remove = onNodeWithTag("editor.field.0.remove").action()
        val updated = ProfileField("Home", "Leeds")
        runOnIdle {
            first(AnnotatedString("Collapsed"))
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

    @Test
    fun reducedLimitKeepsDuplicateRowsDistinctAcrossRemovalUndoAndSave() {
        val link = "https://example.org/" + "long/".repeat(25)
        val original = listOf(
            ProfileField("Site", "first"), ProfileField("City", "York"), ProfileField("Site", link),
            ProfileField("Bike", "Road"), ProfileField("Club", "West"),
        )
        val edited = original.toMutableList().apply { set(2, ProfileField("Site", link + "new")) }
        val extra = ProfileField("Route", "Hills")
        server = server.copy(fields = original)
        for (ru in listOf(false, true)) {
            patches.clear()
            mounted(sheet = true, dark = ru, locale = if (ru) Locale.forLanguageTag("ru") else Locale.ENGLISH) { root ->
                val editor = open(root, ru)
                fun row(path: String) = onNodeWithTag("editor.field.$path")
                runOnIdle {
                    assertEquals(4, editor.model.value.maxFields)
                    assertEquals(original, editor.model.value.profile?.fields)
                }
                original.indices.forEach {
                    row("$it.edit").assertExists()
                    row("$it.name").assertDoesNotExist()
                }
                row("add").assertDoesNotExist()
                row("2.edit").performScrollTo().requestFocus().key(Key.Enter)
                row("2.name").assertIsFocused()
                row("2.value").performScrollTo().assertTextContains(link).performTextReplacement(edited[2].value)
                row("0.remove").performScrollTo().performClick()
                row("1.value").assertTextContains(edited[2].value)
                row("1.name").assertTextContains("Site")
                row("2.name").assertDoesNotExist()
                row("add").assertDoesNotExist()
                runOnIdle { assertEquals(edited.drop(1), editor.model.value.profile?.fields) }
                row("undo").assertIsFocused().key(Key.Enter)
                row("0.name").assertIsFocused()
                row("0.value").assertTextContains("first")
                row("2.value").assertDoesNotExist()
                runOnIdle {
                    assertEquals(edited, editor.model.value.profile?.fields)
                    assertTrue(patches.isEmpty() && imageWrites.isEmpty())
                }
                val stale = row("0.value").fetchSemanticsNode().config[SemanticsActions.SetText].action!!
                row("0.remove").performScrollTo().performClick()
                row("add").assertDoesNotExist()
                row("0.remove").performScrollTo().performClick()
                row("add").performScrollTo().performClick()
                row("3.name").assertIsFocused().performTextReplacement(extra.name)
                row("3.value").performScrollTo().performTextReplacement(extra.value)
                row("add").assertDoesNotExist()
                row("0.edit").performScrollTo().performClick()
                row("0.value").assertTextContains(edited[2].value)
                row("3.name").assertDoesNotExist()
                runOnIdle { stale(AnnotatedString("Removed")) }
                row("3.edit").performScrollTo().performClick()
                row("3.name").assertTextContains(extra.name)
                row("3.value").assertTextContains(extra.value)
                row("3.collapse").performScrollTo().performClick()
                row("3.edit").assertIsFocused()
                val expected = edited.drop(2) + extra
                runOnIdle {
                    assertTrue(patches.isEmpty() && imageWrites.isEmpty())
                    assertEquals(expected, editor.model.value.profile?.fields)
                }
                onNodeWithTag("editor.save").requestFocus().key(Key.Enter)
                runOnIdle { assertEquals(listOf(ProfileUpdate(fields = expected)), patches) }
            }
        }
    }

    @Test
    fun closedEditorCannotEditTheSameRowInAnotherDraft() = mounted { root ->
        val editor = open(root)
        onNodeWithTag("editor.field.0.edit").performScrollTo().performClick()
        val name = onNodeWithTag("editor.field.0.name").fetchSemanticsNode().config[SemanticsActions.SetText].action!!
        val remove = onNodeWithTag("editor.field.0.remove").action()
        onNodeWithTag("editor.close").performClick()
        onNodeWithTag("profile.edit").performScrollTo().performClick()
        onNodeWithTag("editor.field.0.edit").performScrollTo().performClick()
        runOnIdle {
            name(AnnotatedString("Old"))
            remove()
            assertEquals(server, editor.model.value.profile)
            assertFalse(editor.model.value.dirty)
            assertTrue(patches.isEmpty() && imageWrites.isEmpty())
        }
    }
}

class ProfilePhotoNavigationTest : ProfileEditorFixture() {
    private var pick: suspend () -> PlatformFileWrapper? = { null }

    private fun withPicker(
        ru: Boolean = false,
        version: Int = 7,
        sheet: Boolean = true,
        block: ComposeUiTest.(RootComponent) -> Unit,
    ) = mounted(
        sheet = sheet, dark = ru, locale = if (ru) Locale.forLanguageTag("ru") else Locale.ENGLISH, version = version,
        wrap = { content -> CompositionLocalProvider(LocalProfileImagePicker provides { pick() }) { content() } },
        block = block,
    )

    private val png = ByteArrayOutputStream().use {
        ImageIO.write(BufferedImage(6, 4, BufferedImage.TYPE_INT_RGB), "png", it)
        it.toByteArray()
    }

    private fun file(bytes: ByteArray = png) =
        PlatformFileWrapper("sample.png", "png", "", "image/png", bytes.size.toLong(), "${bytes.size} B") { bytes }

    private fun ComposeUiTest.choose(image: ProfileImage, ru: Boolean = false) {
        onNodeWithTag("editor.$image").performScrollTo().requestFocus().key(Key.Enter)
        onNodeWithText(if (ru) "Выбрать изображение" else "Choose image").assertIsDisplayed().performClick()
    }

    private fun ComposeUiTest.preview(image: ProfileImage) {
        waitUntilExactlyOneExists(hasTestTag("editor.photo.preview"), 5_000)
        val bounds = onNodeWithTag("editor.photo.preview").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        if (image == ProfileImage.AVATAR) assertEquals(bounds.width, bounds.height)
        else assertEquals(3f, bounds.width / bounds.height, 0.05f)
    }

    @Test
    fun bothCamerasRemainUsableAfterAnEditIsRevertedBeforeRecomposition() = withPicker { root ->
        val editor = open(root)
        pick = { file() }
        runOnIdle {
            editor.onChange(server.copy(displayName = "Temporary"))
            editor.onChange(server)
        }
        for (target in listOf(ProfileImage.HEADER, ProfileImage.AVATAR)) {
            choose(target)
            preview(target)
            onNodeWithTag("editor.photo.cancel").performClick()
            onNodeWithTag("editor.$target").assertIsFocused()
        }
        assertTrue(imageWrites.isEmpty())
    }

    @Test
    fun largeImageIsSampledAndUnsafeInputsCanBeReplacedWithoutWrites() = withPicker { root ->
        open(root)
        assertEquals(16, com.sedsoftware.tackle.compose.platform.previewSample(12_000, 9_000))
        val oversized = png.copyOf()
        val header = java.nio.ByteBuffer.wrap(oversized)
        header.putInt(16, 32_000)
        header.putInt(20, 32_000)
        header.putInt(29, java.util.zip.CRC32().apply { update(oversized, 12, 17) }.value.toInt())
        var byteReads = 0
        pick = { file().copy(size = Long.MAX_VALUE, readBytes = { byteReads++; png }) }
        choose(ProfileImage.HEADER)
        waitUntilExactlyOneExists(hasTestTag("editor.photo.error"), 5_000)
        assertEquals(0, byteReads)
        pick = { file(oversized) }
        onNodeWithTag("editor.photo.choose").performClick()
        waitUntilExactlyOneExists(hasTestTag("editor.photo.error"), 5_000)
        onNodeWithTag("editor.photo.confirm").assertDoesNotExist()
        val landscape = ByteArrayOutputStream().use {
            ImageIO.write(BufferedImage(4096, 128, BufferedImage.TYPE_INT_RGB), "png", it)
            it.toByteArray()
        }
        assertEquals(1024, landscape.profilePreview().width)
        pick = { file(landscape) }
        onNodeWithTag("editor.photo.choose").performClick()
        preview(ProfileImage.HEADER)
        assertTrue(imageWrites.isEmpty())
        onNodeWithTag("editor.photo.confirm").performClick()
        waitUntil(timeoutMillis = 5_000) { imageWrites.size == 1 }
        assertEquals(landscape.toList(), imageWrites.single().bytes)
    }

    @Test
    fun cancelPickerInvalidImageAndCancelPreviewKeepOriginal() {
        var picked: PlatformFileWrapper? = null
        pick = { picked }
        withPicker { root ->
            val editor = open(root)
            val target = ProfileImage.AVATAR
            choose(target)
            onNodeWithTag("editor.photo.preview").assertDoesNotExist()
            onNodeWithTag("editor.photo.error").assertDoesNotExist()
            onNodeWithTag("editor.AVATAR").assertIsFocused()
            picked = file(byteArrayOf(1, 2, 3))
            choose(target)
            waitUntilExactlyOneExists(hasTestTag("editor.photo.error"), 5_000)
            onNodeWithTag("editor.photo.confirm").assertDoesNotExist()
            picked = file()
            onNodeWithTag("editor.photo.choose").performClick()
            preview(target)
            val obsolete = onNodeWithTag("editor.photo.confirm").action()
            onNodeWithTag("editor.photo.cancel").assertIsFocused().key(Key.Escape)
            onNodeWithTag("editor.photo.preview").assertDoesNotExist()
            onNodeWithTag("editor.AVATAR").assertIsFocused()
            runOnIdle {
                obsolete()
                assertEquals(server, editor.model.value.profile)
                assertFalse(editor.model.value.dirty)
                assertTrue(patches.isEmpty() && imageWrites.isEmpty())
                assertEquals(1, reads)
            }
        }
    }

    @Test
    fun bothPreviewsUploadOnlyConfirmedBytesAndReconcileFromServer() {
        pick = { file() }
        for (image in ProfileImage.entries) {
            imageWrites.clear()
            val ru = image == ProfileImage.HEADER
            val original = server
            withPicker(ru) { root ->
                val editor = open(root, ru)
                choose(image, ru)
                preview(image)
                val confirm = onNodeWithTag("editor.photo.confirm").assertIsDisplayed().action()
                val reply = CompletableDeferred<Unit>()
                val read = CompletableDeferred<EditableProfile>()
                val expected = listOf(ImageWrite(image, "sample.png", png.toList()))
                runOnIdle {
                    assertTrue(imageWrites.isEmpty())
                    imageReply = reply
                    pending = read
                    confirm()
                    confirm()
                    assertEquals(expected, imageWrites)
                    assertEquals(original, editor.model.value.profile)
                    reply.complete(Unit)
                    assertTrue(editor.model.value.refreshing)
                    confirm()
                    editor.onRetry()
                    editor.onSave()
                    editor.onDelete(ProfileImage.AVATAR)
                    assertEquals(expected, imageWrites)
                    server = if (ru) original.copy(header = "cover") else original.copy(avatar = "photo", avatarStatic = "static")
                    read.complete(server)
                    pending = null
                    assertEquals(server, editor.model.value.profile)
                    assertEquals(server.avatarStatic, account.ownAvatar)
                    assertFalse(editor.model.value.dirty)
                    assertTrue(patches.isEmpty())
                }
            }
        }
    }

    @Test
    fun rejectedUploadRetriesSameFileWhileFailedRefreshOnlyReads() {
        val sourceBytes = png.copyOf()
        pick = { file(sourceBytes) }
        withPicker { root ->
            val editor = open(root)
            choose(ProfileImage.AVATAR)
            preview(ProfileImage.AVATAR)
            sourceBytes.fill(0)
            val upload = ImageWrite(ProfileImage.AVATAR, "sample.png", png.toList())
            imageReply = CompletableDeferred<Unit>().apply { completeExceptionally(IllegalStateException("Upload")) }
            onNodeWithTag("editor.photo.confirm").performClick()
            runOnIdle {
                assertEquals(listOf(upload), imageWrites)
                assertEquals(server, editor.model.value.profile)
                imageReply = null
                failRead = true
            }
            onNodeWithText("Retry").performClick()
            onNodeWithTag("editor.AVATAR").assertIsNotEnabled()
            runOnIdle {
                assertTrue(editor.model.value.refreshFailed)
                assertEquals(server, editor.model.value.profile)
                failRead = false
                server = server.copy(avatar = "new", avatarStatic = "new-static")
            }
            onNodeWithText("Reload again").performClick()
            runOnIdle {
                assertEquals(listOf(upload, upload), imageWrites)
                assertEquals(server, editor.model.value.profile)
                assertEquals("new-static", account.ownAvatar)
                assertTrue(patches.isEmpty())
            }
        }
    }

    @Test
    fun removalNeedsSupportAndExistingImage() {
        withPicker(version = 0) { root ->
            val editor = open(root)
            onNodeWithTag("editor.AVATAR").performClick()
            onNodeWithText("Choose image").assertIsDisplayed()
            onNodeWithText("Delete").assertDoesNotExist()
            runOnIdle {
                editor.onDelete(ProfileImage.AVATAR)
                assertTrue(imageWrites.isEmpty())
            }
        }
        withPicker { root ->
            val editor = open(root)
            onNodeWithTag("editor.HEADER").performClick()
            onNodeWithText("Choose image").assertIsDisplayed()
            onNodeWithText("Delete").assertDoesNotExist()
            runOnIdle {
                editor.onDelete(ProfileImage.HEADER)
                assertTrue(imageWrites.isEmpty())
            }
        }
    }

    @Test
    fun cancellationAndRejectedRemovalPreserveAvatarUntilConfirmedRead() = withPicker { root ->
        val editor = open(root)
        val camera = onNodeWithTag("editor.AVATAR")
        camera.performClick()
        onNodeWithText("Delete").performClick()
        val obsolete = onNodeWithTag("editor.photo.confirm").action()
        onNodeWithTag("editor.photo.cancel").assertIsFocused().key(Key.Enter)
        camera.assertIsFocused().key(Key.Enter)
        onNodeWithText("Delete").performClick()
        runOnIdle {
            obsolete()
            assertTrue(imageWrites.isEmpty())
            assertEquals(server, editor.model.value.profile)
            imageReply = CompletableDeferred<Unit>().apply { completeExceptionally(IllegalStateException("Delete")) }
        }
        val confirm = onNodeWithTag("editor.photo.confirm").action()
        val deletion = ImageWrite(ProfileImage.AVATAR)
        runOnIdle {
            confirm()
            confirm()
            assertEquals(listOf(deletion), imageWrites)
            assertEquals(server, editor.model.value.profile)
            assertEquals("avatar", account.ownAvatar)
            imageReply = null
            server = server.copy(avatar = "", avatarStatic = "")
        }
        onNodeWithText("Retry").performClick()
        runOnIdle {
            assertEquals(listOf(deletion, deletion), imageWrites)
            assertEquals(server, editor.model.value.profile)
            assertEquals("", account.ownAvatar)
            assertTrue(patches.isEmpty())
        }
    }

    @Test
    fun failedPickerAndDirtyDraftDoNotWriteImages() {
        pick = { error("No picker access") }
        withPicker { root ->
            val editor = open(root)
            choose(ProfileImage.HEADER)
            waitUntilExactlyOneExists(hasTestTag("editor.photo.error"), 5_000)
            onNodeWithTag("editor.photo.cancel").performClick()
            val camera = onNodeWithTag("editor.HEADER")
            val openPhoto = camera.assertIsFocused().action()
            onNodeWithTag("editor.name").performScrollTo().performTextReplacement("Draft")
            camera.assertIsNotEnabled()
            runOnIdle {
                openPhoto()
                editor.onDelete(ProfileImage.AVATAR)
                editor.onUploadWrapped(ProfileImage.HEADER, file())
                assertEquals(server.copy(displayName = "Draft"), editor.model.value.profile)
                assertTrue(imageWrites.isEmpty() && patches.isEmpty())
                assertEquals(1, reads)
            }
            onNodeWithText("Choose image").assertDoesNotExist()
        }
    }

    @Test
    fun desktopPickerReadErrorAndHeaderDeleteUseSeparateActions() {
        server = server.copy(header = "old-cover")
        pick = { file().copy(readBytes = { error("Unreadable") }) }
        withPicker(sheet = false) { root ->
            val editor = open(root)
            choose(ProfileImage.HEADER)
            waitUntilExactlyOneExists(hasTestTag("editor.photo.error"), 5_000)
            onNodeWithTag("editor.photo.cancel").assertIsFocused().key(Key.Escape)
            onNodeWithTag("editor.HEADER").assertIsFocused().key(Key.Enter)
            onNodeWithText("Delete").performClick()
            val response = CompletableDeferred<EditableProfile>()
            runOnIdle {
                assertTrue(imageWrites.isEmpty())
                pending = response
            }
            onNodeWithTag("editor.photo.confirm").requestFocus().key(Key.Enter)
            runOnIdle {
                assertEquals(server, editor.model.value.profile)
                assertTrue(editor.model.value.refreshing)
                val token = account.token
                account.token = "other"
                account.token = token
                response.complete(server.copy(header = "", avatarStatic = "late"))
                editor.onRetry()
                assertEquals("avatar", account.ownAvatar)
                assertFalse(editor.model.value.open)
                assertEquals(listOf(ImageWrite(ProfileImage.HEADER)), imageWrites)
                assertTrue(patches.isEmpty())
            }
        }
    }

    @Test
    fun stalePreviewConfirmCannotCrossCloseOrTokenRoundTrip() {
        pick = { file() }
        withPicker { root ->
            val editor = open(root)
            choose(ProfileImage.AVATAR)
            preview(ProfileImage.AVATAR)
            val first = onNodeWithTag("editor.photo.confirm").action()
            runOnIdle {
                editor.onClose()
                editor.onOpen()
            }
            choose(ProfileImage.AVATAR)
            preview(ProfileImage.AVATAR)
            val second = onNodeWithTag("editor.photo.confirm").action()
            runOnIdle {
                first()
                assertTrue(imageWrites.isEmpty())
                val token = account.token
                account.token = "other"
                account.token = token
                second()
                assertFalse(editor.model.value.open)
                assertTrue(imageWrites.isEmpty() && patches.isEmpty())
            }
            onNodeWithTag("editor.photo.preview").assertDoesNotExist()
        }
    }

    @Test
    fun latePickerCannotTargetReopenedEditorOrRestoredCredentials() {
        for (switch in listOf(false, true)) {
            val started = CompletableDeferred<Unit>()
            val result = CompletableDeferred<PlatformFileWrapper>()
            val returned = CompletableDeferred<Unit>()
            pick = {
                withContext(NonCancellable) {
                    started.complete(Unit)
                    result.await().also { returned.complete(Unit) }
                }
            }
            withPicker { root ->
                val editor = open(root)
                choose(ProfileImage.AVATAR)
                waitUntil(timeoutMillis = 5_000) { started.isCompleted }
                runOnIdle {
                    if (switch) {
                        val token = account.token
                        account.token = "other"
                        account.token = token
                    } else {
                        editor.onClose()
                        editor.onOpen()
                    }
                    result.complete(file())
                }
                waitUntil(timeoutMillis = 5_000) { returned.isCompleted }
                onNodeWithTag("editor.photo.preview").assertDoesNotExist()
                onNodeWithTag("editor.photo.error").assertDoesNotExist()
                onNodeWithTag("editor.photo.confirm").assertDoesNotExist()
                runOnIdle {
                    if (switch) assertFalse(editor.model.value.open) else assertEquals(server, editor.model.value.profile)
                    assertTrue(imageWrites.isEmpty() && patches.isEmpty())
                    assertEquals("avatar", account.ownAvatar)
                }
            }
        }
    }
}

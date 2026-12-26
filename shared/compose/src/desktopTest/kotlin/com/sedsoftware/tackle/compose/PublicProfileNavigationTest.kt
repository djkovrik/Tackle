@file:OptIn(androidx.compose.ui.test.ExperimentalTestApi::class)

package com.sedsoftware.tackle.compose

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.click
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.compose.ui.CompositionLocalProviders.LocalImageRequestObserver
import com.sedsoftware.tackle.domain.TackleException
import com.sedsoftware.tackle.domain.api.AuthorizedApi
import com.sedsoftware.tackle.domain.api.SessionRevisionSource
import com.sedsoftware.tackle.domain.api.TackleSettings
import com.sedsoftware.tackle.domain.model.Account
import com.sedsoftware.tackle.domain.model.Instance
import com.sedsoftware.tackle.domain.model.Relationship
import com.sedsoftware.tackle.root.RootComponent
import com.sedsoftware.tackle.root.RootComponent.Child
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow

class PublicProfileNavigationTest : PostCommandsFixture() {
    private val reads = mutableListOf<String>()
    private val destination = other.account.copy(id = "007", acct = "rider@new.example", displayName = "New rider")
    private var author = other.account.copy(
        displayName = "", username = "Cyclist", note = "<p>Books &amp; bikes</p>", showFeatured = false,
        headerStatic = "", avatarStatic = "", statusesCount = 1284,
    )
    private var stalled: CompletableDeferred<Account>? = null
    private var relation: CompletableDeferred<Unit>? = null
    private var familiar: CompletableDeferred<Unit>? = null
    private val offline = TackleException.RemoteServerException("private payload", 503, "private payload")

    override fun testSettings(instance: Instance, own: Account): TackleSettings {
        val base = super.testSettings(instance, own)
        account = object : TackleSettings by base, SessionRevisionSource {
            override val sessionRevision = MutableStateFlow(0L)
            override var token = base.token
                set(value) {
                    field = value
                    sessionRevision.value++
                }
        }
        return account
    }

    override fun authorizedApi(default: AuthorizedApi) = object : AuthorizedApi by super.authorizedApi(default) {
        override suspend fun getAccount(id: String): Account {
            reads += "profile/$id"
            return stalled?.await() ?: if (id == destination.id) destination else author
        }

        override suspend fun getRelationships(ids: List<String>): List<Relationship> {
            reads += "relationship/${ids.single()}"
            relation?.await()
            return listOf(Relationship(ids.single(), note = "private note"))
        }

        override suspend fun getFamiliarFollowers(id: String): List<Account> {
            reads += "familiar/$id"
            familiar?.await()
            return listOf(destination)
        }
    }

    private fun RootComponent.profile() = assertIs<Child.AccountProfile>(childStack.value.active.instance).component

    private fun ComposeUiTest.assertUsefulProfile(ru: Boolean) {
        onNodeWithText("Cyclist").assertExists()
        onNodeWithText("@alex@example.org").assertExists()
        onNodeWithText("Books & bikes").assertExists()
        onNodeWithTag("public.scroll").assertIsDisplayed()
        onNodeWithTag("public.POSTS").assertHeightIsAtLeast(48.dp)
        onNodeWithContentDescription(if (ru) "Посты, 1284" else "Posts, 1284").assertExists()
        onNodeWithText("private", substring = true).assertDoesNotExist()
        onNodeWithContentDescription("private", substring = true).assertDoesNotExist()
    }

    @Test
    fun independentLocalRetriesKeepSectionsAndNeverReplayASuccessfulRead() {
        rows = listOf(other)
        for (ru in listOf(false, true)) {
            reads.clear()
            val status = CompletableDeferred<Unit>()
            val known = CompletableDeferred<Unit>()
            relation = status
            familiar = known
            mounted(sheet = true, locale = if (ru) Locale("ru") else Locale.ENGLISH, dark = ru) { root ->
                onNodeWithText("Alex").performClick()
                assertUsefulProfile(ru)
                onNodeWithTag("public.cover").assertDoesNotExist()
                val posts = onNodeWithTag("public.POSTS").getUnclippedBoundsInRoot()
                assertTrue(onNodeWithTag("public.FOLLOWING").getUnclippedBoundsInRoot().top >= posts.bottom)
                onNodeWithText(if (ru) "Подписаться" else "Follow").assertDoesNotExist()
                runOnIdle {
                    known.completeExceptionally(offline)
                    status.completeExceptionally(offline)
                }
                assertUsefulProfile(ru)
                val retry = onNodeWithTag("public.relationship").performScrollTo().requestFocus()
                val stale = retry.action()
                val pending = CompletableDeferred<Unit>()
                runOnIdle { relation = pending }
                retry.key(Key.Enter)
                val expected = listOf("profile/2", "relationship/2", "familiar/2", "relationship/2")
                runOnIdle {
                    stale()
                    root.profile().onRetry()
                    assertEquals(expected, reads)
                    pending.complete(Unit)
                }
                onNodeWithTag("public.relationship").assertDoesNotExist()
                assertUsefulProfile(ru)
                onNodeWithText(if (ru) "Подписаться" else "Follow").performScrollTo().assertIsDisplayed()
                runOnIdle {
                    assertTrue(root.profile().model.value.familiarFailed)
                    assertEquals(expected, reads)
                    familiar = null
                }
                onNodeWithTag("public.familiar").performScrollTo().performClick()
                onNodeWithTag("public.readers").assertTextContains("New rider").performScrollTo().assertIsDisplayed()
                onNodeWithTag("public.familiar").assertDoesNotExist()
                assertEquals(expected + "familiar/2", reads)
            }
        }
    }

    @Test
    fun skeletonAndFullFailureDoNotStartSocialReadsUntilTheAccountArrives() {
        rows = listOf(other)
        val result = CompletableDeferred<Account>()
        stalled = result
        mounted { root ->
            onNodeWithText("Alex").performClick()
            onNodeWithContentDescription("Loading profile…").assertExists()
            onNodeWithContentDescription("Close screen").assertIsDisplayed()
            onNodeWithContentDescription("Profile actions").assertDoesNotExist()
            runOnIdle {
                result.completeExceptionally(offline)
                stalled = null
            }
            onNodeWithText("Couldn’t load this profile").assertIsDisplayed()
            onNodeWithText("private payload", substring = true).assertDoesNotExist()
            assertEquals(listOf("profile/2"), reads)
            onNodeWithTag("public.retry").requestFocus().key(Key.Enter)
            assertUsefulProfile(false)
            val posts = onNodeWithTag("public.POSTS").getUnclippedBoundsInRoot()
            assertEquals(posts.top, onNodeWithTag("public.FOLLOWING").getUnclippedBoundsInRoot().top)
            runOnIdle { root.profile().onRetry() }
            assertEquals(listOf("profile/2", "profile/2", "relationship/2", "familiar/2"), reads)
        }
    }

    @Test
    fun movedRowUsesStableIdAndReturnsToOriginalPositionEvenAfterTargetFailure() {
        rows = listOf(other)
        author = author.copy(moved = destination, headerStatic = "https://profile.invalid/photo", note = "Cycling ".repeat(LONG_BIO_REPETITIONS))
        mounted(sheet = true) { root ->
            onNodeWithText("Alex").performClick()
            onNodeWithTag("public.cover").assertHeightIsEqualTo(96.dp)
            onNodeWithText("Follow").assertDoesNotExist()
            val previous = runOnIdle { root.profile() }
            val row = onNodeWithTag("public.moved").assertTextContains("@rider@new.example")
            onNodeWithTag("public.scroll").performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, PROFILE_OFFSET) }
            val top = row.requestFocus().getUnclippedBoundsInRoot().top
            val obsolete = row.action()
            runOnIdle { stalled = CompletableDeferred<Account>().also { it.completeExceptionally(offline) } }
            row.key(Key.Enter)
            onNodeWithText("@rider@new.example").assertIsDisplayed()
            runOnIdle {
                obsolete()
                previous.onBack()
                assertEquals(1, reads.count { it == "profile/007" })
                stalled = null
            }
            onNodeWithTag("public.retry").performScrollTo().performClick()
            onNodeWithText("New rider").assertIsDisplayed()
            runOnIdle {
                assertEquals(destination.id, root.profile().model.value.account?.id)
                root.onBack()
            }
            assertEquals(top, row.assertIsFocused().getUnclippedBoundsInRoot().top)
            runOnIdle {
                obsolete()
                assertSame(previous, root.profile())
                root.onBack()
            }
            onNodeWithText("Alex").performClick()
            runOnIdle {
                val reopened = root.profile()
                obsolete()
                previous.onMovedClick()
                previous.onBack()
                assertSame(reopened, root.profile())
                assertEquals(2, reads.count { it == "profile/007" })
            }
        }
    }

    @Test
    fun mismatchedMovedAccountNeverStartsSocialReadsOrChangesRetryIdentity() {
        rows = listOf(other)
        author = author.copy(moved = destination)
        mounted(sheet = true) { root ->
            onNodeWithText("Alex").performClick()
            runOnIdle { stalled = CompletableDeferred(author) }
            onNodeWithTag("public.moved").performClick()
            val retry = onNodeWithTag("public.retry").performScrollTo()
            val stale = retry.action()
            runOnIdle { stalled = CompletableDeferred(author.copy(id = "")) }
            retry.performClick()
            retry.assertExists()
            runOnIdle {
                stale()
                assertEquals(null, root.profile().model.value.account)
                assertEquals(listOf("profile/2", "relationship/2", "familiar/2", "profile/007", "profile/007"), reads)
                stalled = null
            }
            retry.performClick()
            onNodeWithText("New rider").assertIsDisplayed()
            assertEquals(listOf("profile/007", "relationship/007", "familiar/007"), reads.takeLast(SUCCESSFUL_READS))
        }
    }

    @Test
    fun staleRetriesCannotRepeatNewFailuresAfterBack() {
        rows = listOf(other)
        author = author.copy(moved = destination)
        familiar = CompletableDeferred<Unit>().also { it.completeExceptionally(offline) }
        relation = familiar
        mounted(sheet = true) { root ->
            onNodeWithText("Alex").performClick()
            val first = onNodeWithTag("public.relationship").action()
            val second = onNodeWithTag("public.familiar").action()
            onNodeWithTag("public.moved").performClick()
            onNodeWithText("New rider").assertIsDisplayed()
            runOnIdle { root.onBack() }
            val retry = onNodeWithTag("public.relationship").performScrollTo()
            onNodeWithTag("public.familiar").assertExists()
            val previous = reads.toList()
            runOnIdle {
                first()
                second()
                assertEquals(previous, reads)
            }
            retry.performClick()
            retry.assertExists()
            assertEquals(previous + "relationship/2", reads)
        }
    }

    @Test
    fun touchReturnsToMovedRowWithItsOwnFocus() {
        rows = listOf(other)
        author = author.copy(moved = destination)
        mounted(sheet = true) { root ->
            onNodeWithText("Alex").performClick()
            val row = onNodeWithTag("public.moved").performScrollTo()
            val top = row.getUnclippedBoundsInRoot().top
            row.performTouchInput { click() }
            runOnIdle {
                assertEquals(destination.id, root.profile().model.value.account?.id)
                assertTrue(systemBack.back())
            }
            assertEquals(top, row.assertIsFocused().getUnclippedBoundsInRoot().top)
        }
    }

    @Test
    fun invalidTargetsAndMissingCoverDoNotExposeCommandsOrFetchPlaceholder() {
        rows = listOf(other)
        val images = mutableSetOf<String>()
        val missing = "https://profile.invalid/headers/original/missing.png?version=3"
        mounted(wrap = { content ->
            CompositionLocalProvider(LocalImageRequestObserver provides { images.add(it) }) { content() }
        }) { root ->
            for (id in listOf("", "  ", author.id, " 2 ")) {
                runOnIdle { author = author.copy(headerStatic = missing, moved = destination.copy(id = id)) }
                onNodeWithText("Alex").performClick()
                onNodeWithTag("public.moved").assertDoesNotExist()
                onNodeWithTag("public.cover").assertDoesNotExist()
                runOnIdle {
                    val retained = root.profile()
                    retained.onMovedClick()
                    assertSame(retained, root.profile())
                    root.onBack()
                }
            }
            assertTrue(missing !in images)
        }
    }

    @Test
    fun restoredCredentialsCannotReviveLateSocialSuccessOrUnauthorizedFailure() {
        rows = listOf(other)
        author = author.copy(moved = destination)
        val delayed = CompletableDeferred<Unit>()
        relation = delayed
        val failed = CompletableDeferred<Unit>()
        familiar = failed
        mounted { root ->
            onNodeWithText("Alex").performClick()
            val moved = onNodeWithTag("public.moved").action()
            runOnIdle {
                account.token = "other"
                account.token = credentials.token
                delayed.complete(Unit)
                failed.completeExceptionally(TackleException.RemoteServerException(null, UNAUTHORIZED, null))
                moved()
            }
            runOnIdle {
                val model = root.profile().model.value
                assertEquals(author, model.account)
                assertEquals(null, model.relationship)
                assertTrue(model.relationshipBusy && model.familiarBusy)
                assertEquals(credentials.token, account.token)
                assertEquals(listOf("profile/2", "relationship/2", "familiar/2"), reads)
            }
        }
    }
}

private const val LONG_BIO_REPETITIONS = 80
private const val PROFILE_OFFSET = 65f
private const val UNAUTHORIZED = 401
private const val SUCCESSFUL_READS = 3

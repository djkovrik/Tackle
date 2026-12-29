@file:Suppress("MagicNumber")
@file:OptIn(androidx.compose.ui.test.ExperimentalTestApi::class)

package com.sedsoftware.tackle.compose

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.Dp
import com.sedsoftware.tackle.compose.ui.status.StatusPreviewStubs
import com.sedsoftware.tackle.domain.api.AuthorizedApi
import com.sedsoftware.tackle.domain.api.DiscoveryApi
import com.sedsoftware.tackle.domain.model.FeaturedTag
import com.sedsoftware.tackle.domain.model.Status
import com.sedsoftware.tackle.domain.model.params.ParamsPagination
import com.sedsoftware.tackle.domain.model.type.ProfileSection
import com.sedsoftware.tackle.domain.model.PublicFeedAccess
import com.sedsoftware.tackle.domain.model.StatusPage
import kotlinx.coroutines.CompletableDeferred
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PublicationsFeedsTest : NavigationTestSession() {
    private data class Flags(val local: Boolean?, val remote: Boolean?, val onlyMedia: Boolean? = null)
    private data class Anchor(val text: String, val top: Dp)

    private val reads = mutableListOf<Flags>()
    private val remotePage = CompletableDeferred<StatusPage>()
    private var remoteReturned = false
    private var access: PublicFeedAccess? = null
    private var accessReads = 0
    private var trendsReads = 0
    private var allEmpty = false

    override fun discoveryApi(default: DiscoveryApi): DiscoveryApi = object : DiscoveryApi by default {
        override suspend fun getTrendingStatuses(offset: Int, limit: Int): List<Status> {
            trendsReads++
            return listOf(syntheticPost("400", "Trending fixture"))
        }
    }

    // Observe the request after the real StatusListManager and gateway have mapped the timeline.
    override fun authorizedApi(default: AuthorizedApi): AuthorizedApi = object : AuthorizedApi by default {
        override suspend fun publicFeedAccess(): PublicFeedAccess? {
            accessReads++
            return access
        }

        override suspend fun getAccountFeaturedTags(id: String) = listOf(FeaturedTag("7", "cycling"))

        override suspend fun accountStatuses(
            id: String,
            section: ProfileSection,
            pagination: ParamsPagination,
            tagged: String?,
        ): StatusPage {
            if (tagged == null) {
                assertEquals(ProfileSection.POSTS, section)
                return StatusPage(emptyList(), null)
            }
            assertEquals("cycling", tagged)
            return page("Tagged", 120)
        }

        override suspend fun getStatus(id: String): Status = syntheticPost(id, "Tagged post $id")

        override suspend fun getPublicTimeline(
            local: Boolean?,
            remote: Boolean?,
            onlyMedia: Boolean?,
            maxId: String?,
            sinceId: String?,
            minId: String?,
            limit: Int?,
        ): StatusPage {
            reads += Flags(local, remote, onlyMedia)
            return when {
                remote == true -> remotePage.await().also { remoteReturned = true }
                local == true -> page("Local", 118)
                allEmpty -> StatusPage(emptyList(), null)
                else -> page("All", 120)
            }
        }
    }

    @Test
    fun authorTagReturnsFromThreadToTheSamePartialRow() = withSession {
        onNodeWithContentDescription("Profile").performClick()
        onNodeWithText("Find by address").performScrollTo().performClick()
        onNodeWithText("Account address").performScrollTo().performTextInput("alex@example.org")
        onNodeWithText("Find profile").performScrollTo().performClick()
        onNodeWithText("#cycling").performScrollTo().performClick()
        onNodeWithText("#cycling").assertIsDisplayed()
        val anchor = scroll("Tagged post 115", index = 5, offsetPx = 11)
        onNodeWithText(anchor.text, useUnmergedTree = true).performTouchInput { click() }
        onNodeWithText("Thread").assertIsDisplayed()
        onNodeWithContentDescription("Close screen").performClick()
        onNodeWithText("#cycling").assertIsDisplayed()
        assertAnchor(anchor)
    }

    @Test
    fun restrictedPublicationsOpenRealTrendingPostsAndReturnToTheSameTab() = withSession {
        allEmpty = true
        access = PublicFeedAccess(local = false, remote = false)
        onNodeWithContentDescription("Publications").performClick()
        onNodeWithText("You need special permission to read these feeds on example.org.").assertIsDisplayed()
        onNodeWithText("Trending posts").performClick()
        onNodeWithText("Posts").assertIsSelected()
        onNodeWithText("Trending fixture", useUnmergedTree = true).assertIsDisplayed()
        runOnIdle { systemBack.back() }
        onNodeWithText("All").assertIsSelected()
        onNodeWithText("Trending posts").assertIsDisplayed()
        assertEquals(1, trendsReads)
        assertEquals(1, accessReads)
    }

    @Test
    fun remoteRestrictionOpensLocalAndPreservesTheUnion() = withSession {
        access = PublicFeedAccess(local = true, remote = false)
        val all = openAndScrollAll()
        remotePage.complete(StatusPage(emptyList(), null))
        select("Remote")
        onNodeWithText("Local posts").performClick()
        onNodeWithText("Local").assertIsSelected()
        onNodeWithText("Local post 118", useUnmergedTree = true).assertIsDisplayed()
        select("All")
        assertAnchor(all)
        assertEquals(listOf(Flags(null, null), Flags(null, true), Flags(true, null)), reads)
        assertEquals(1, accessReads)
        assertEquals(0, trendsReads)
    }

    @Test
    fun lateEmptyRemoteStaysEmptyWithoutReplacingAllOrRefetching() = withSession {
        val all = openAndScrollAll()
        select("Local")
        val local = scroll("Local post 109", index = 9, offsetPx = 15)
        select("Remote")
        onNodeWithContentDescription("Loading feed").assertIsDisplayed()
        assertSingleReadPerSource()

        select("All")
        assertAnchor(all)
        val neighbour = onNodeWithText("All post 114", useUnmergedTree = true)
        val before = neighbour.assertIsDisplayed().getUnclippedBoundsInRoot()
        val mounted = onNode(hasScrollToIndexAction()).fetchSemanticsNode().id
        runOnIdle {
            assertFalse(remoteReturned)
            // A disabled remote timeline can return HTTP 200 with [] and no pagination links.
            assertTrue(remotePage.complete(StatusPage(emptyList(), null)))
        }
        waitForIdle()
        assertTrue(remoteReturned)
        assertEquals(before, neighbour.assertIsDisplayed().getUnclippedBoundsInRoot())
        assertEquals(mounted, onNode(hasScrollToIndexAction()).fetchSemanticsNode().id)
        assertAnchor(all)
        assertSingleReadPerSource()

        select("Remote")
        onNodeWithText("No public posts here yet.").assertIsDisplayed()
        onNodeWithText(all.text).assertDoesNotExist()
        onNodeWithText(local.text).assertDoesNotExist()
        assertNoFailure()
        select("Local")
        assertAnchor(local)
        select("All")
        assertAnchor(all)
        assertSingleReadPerSource()
    }

    @Test
    fun threePopulatedFeedsRestoreDifferentInteriorRowsAndPartialOffsets() = withSession {
        remotePage.complete(page("Remote", 215))
        val all = openAndScrollAll()
        select("Local")
        val local = scroll("Local post 109", index = 9, offsetPx = 15)
        select("Remote")
        val remote = scroll("Remote post 202", index = 13, offsetPx = 23)

        select("All")
        assertAnchor(all)
        select("Local")
        assertAnchor(local)
        select("Remote")
        assertAnchor(remote)
        assertSingleReadPerSource()
    }

    private fun ComposeUiTest.openAndScrollAll(): Anchor {
        onNodeWithContentDescription("Publications").performClick()
        onNodeWithText("All").assertIsSelected()
        return scroll("All post 115", index = 5, offsetPx = 7)
    }

    private fun ComposeUiTest.select(tab: String) {
        onNodeWithText(tab).performClick().assertIsSelected()
        waitForIdle()
    }

    private fun ComposeUiTest.scroll(text: String, index: Int, offsetPx: Int): Anchor {
        val list = onNode(hasScrollToIndexAction())
        list.performScrollToIndex(index)
        val row = onNodeWithText(text, useUnmergedTree = true)
        val aligned = row.assertIsDisplayed().getUnclippedBoundsInRoot().top
        list.performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, offsetPx.toFloat()) }
        waitForIdle()
        val top = row.assertIsDisplayed().getUnclippedBoundsInRoot().top
        assertEquals(offsetPx, with(density) { (aligned - top).roundToPx() })
        return Anchor(text, top)
    }

    private fun ComposeUiTest.assertAnchor(anchor: Anchor) {
        val row = onNodeWithText(anchor.text, useUnmergedTree = true)
        assertEquals(anchor.top, row.assertIsDisplayed().getUnclippedBoundsInRoot().top)
        onNodeWithText("No public posts here yet.").assertDoesNotExist()
        assertNoFailure()
    }

    private fun ComposeUiTest.assertNoFailure() {
        onNodeWithContentDescription("Loading feed").assertDoesNotExist()
        onNodeWithText("Could not load the feed").assertDoesNotExist()
        onNodeWithText("Could not refresh the feed").assertDoesNotExist()
        onNodeWithText("Retry").assertDoesNotExist()
    }

    private fun assertSingleReadPerSource() {
        assertEquals(listOf(Flags(null, null), Flags(true, null), Flags(null, true)), reads)
    }

    // Overlapping IDs deliberately carry source-specific text so the wrong child cannot pass by key alone.
    private fun page(source: String, newest: Int): StatusPage {
        val rows = List(25) { index ->
            val id = (newest - index).toString()
            val body = "$source post $id"
            syntheticPost(id, body)
        }
        return StatusPage(rows, null)
    }
}

internal fun syntheticPost(id: String, body: String): Status {
    val sample = StatusPreviewStubs.status
    val author = sample.account.copy(
        id = "7", username = "writer", acct = "writer@example.org", displayName = "Writer",
        url = "https://example.org/@writer", uri = "https://example.org/users/writer",
        avatar = "", avatarStatic = "", header = "", headerStatic = "",
    )
    return sample.copy(
        id = id, account = author, content = body, contentAsPlainText = body, text = body,
        url = "https://example.org/@writer/$id", uri = "https://example.org/users/writer/statuses/$id",
    )
}

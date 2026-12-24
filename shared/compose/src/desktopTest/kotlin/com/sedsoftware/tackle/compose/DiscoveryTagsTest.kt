@file:Suppress("MagicNumber")
@file:OptIn(androidx.compose.ui.test.ExperimentalTestApi::class)

package com.sedsoftware.tackle.compose

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.compose.designsystem.control.compactButtonStyle
import com.sedsoftware.tackle.compose.designsystem.theme.MulberryTheme
import com.sedsoftware.tackle.domain.api.AuthorizedApi
import com.sedsoftware.tackle.domain.api.DiscoveryApi
import com.sedsoftware.tackle.domain.api.TackleSettings
import com.sedsoftware.tackle.domain.model.Account
import com.sedsoftware.tackle.domain.model.HashTag
import com.sedsoftware.tackle.domain.model.HashTagHistory
import com.sedsoftware.tackle.domain.model.HashTagPage
import com.sedsoftware.tackle.domain.model.Instance
import com.sedsoftware.tackle.domain.model.StatusPage
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred

class DiscoveryTagsTest : PostCommandsFixture() {
    private val days = List(7) { HashTagHistory((1_728_000_000L + it * 86_400L).toString(), it.toString(), "999") }
    private val topic = HashTag("горы", "", emptyList(), false, true, true, false)
    private var topics = List(40) { topic.copy(name = "topic$it", history = days.reversed()) }
    private val offsets = mutableListOf<Int>()
    private val timelines = mutableListOf<String>()
    private val details = mutableListOf<String>()
    private val writes = mutableListOf<Pair<String, Boolean>>()
    private var timelineGate: CompletableDeferred<Unit>? = null
    private var omitWeek = false
    private var failDetails = false
    private var failSave = false
    private var pending: CompletableDeferred<Unit>? = null

    override fun testSettings(instance: Instance, own: Account): TackleSettings {
        val base = super.testSettings(instance, own)
        account = object : TackleSettings by base {
            override var token = base.token
        }
        return account
    }

    override fun authorizedApi(default: AuthorizedApi) = object : AuthorizedApi by super.authorizedApi(default) {
        override suspend fun getHashTagTimeline(
            hashTag: String, local: Boolean?, remote: Boolean?, onlyMedia: Boolean?,
            maxId: String?, sinceId: String?, minId: String?, limit: Int?,
        ): StatusPage {
            timelines += hashTag
            timelineGate?.await()
            return StatusPage(listOf(other.copy(id = "777", contentAsPlainText = "Scoped post")), null)
        }
    }

    override fun discoveryApi(default: DiscoveryApi) = object : DiscoveryApi by default {
        override suspend fun getTrendingTags(offset: Int, limit: Int): List<HashTag> {
            offsets += offset
            return topics.drop(offset).take(limit)
        }

        override suspend fun getFollowedTags(maxId: String?, limit: Int) = HashTagPage(topics, null)

        override suspend fun getTag(name: String): HashTag {
            details += name
            check(!failDetails)
            return topics.single { it.name == name }
        }

        override suspend fun followTag(name: String) = save(name, true)
        override suspend fun unfollowTag(name: String) = save(name, false)

        private suspend fun save(name: String, following: Boolean): HashTag {
            writes += name to following
            pending?.await()
            check(!failSave)
            return topics.single { it.name == name }.let { it.copy(following = following, history = if (omitWeek) emptyList() else it.history) }
        }
    }

    @Test
    fun enterOpensOneTimelineAndBackRestoresPageTwoOffsetAndFocus() = mounted {
        onNodeWithContentDescription("Explore").performClick()
        val list = onNodeWithTag("tags.list")
        list.performScrollToIndex(20)
        onNodeWithText("Load more").performClick()
        list.performScrollToIndex(20)
        list.performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 17f) }
        val anchor = onNodeWithTag("tags.row.topic20")
        val y = anchor.getUnclippedBoundsInRoot().top
        val row = onNodeWithTag("tags.row.topic22")
        row.requestFocus().key(Key.Enter)
        onNodeWithTag("tag.compact").assertIsDisplayed()
        onNodeWithText("Scoped post", substring = true).assertIsDisplayed()
        onNodeWithContentDescription("Close screen").requestFocus().key(Key.Enter)
        row.assertIsFocused()
        assertEquals(y, anchor.getUnclippedBoundsInRoot().top)
        runOnIdle {
            assertEquals(listOf(0, 20), offsets)
            assertEquals(listOf("topic22"), timelines)
            assertEquals(timelines, details)
            assertTrue(writes.isEmpty())
        }
    }

    @Test
    fun onlyCompleteWeeksShowDailyValuesIncludingZero() = mounted {
        topics = listOf(
            topic.copy(name = "zero", history = days.map { it.copy(uses = "0") }),
            topic.copy(name = "duplicate", history = days.drop(1) + days.last()),
            topic.copy(name = "invalid", history = days.drop(1) + days.first().copy(uses = "?")),
            topic.copy(name = "valid", history = days.reversed()),
        )
        onNodeWithContentDescription("Explore").performClick()
        onNodeWithText("0 posts in 7 days").assertIsDisplayed()
        onNodeWithContentDescription("Daily posts, oldest first: 0, 0, 0, 0, 0, 0, 0").assertIsDisplayed()
        onNodeWithText("21 posts in 7 days").assertIsDisplayed()
        onNodeWithContentDescription("Daily posts, oldest first: 0, 1, 2, 3, 4, 5, 6").assertIsDisplayed()
        onNodeWithText("#duplicate").performClick()
        onNodeWithText("posts in 7 days", substring = true).assertDoesNotExist()
        onNodeWithText("Follow").assertIsDisplayed()
    }

    @Test
    fun tagFollowBlocksCloseUntilAcknowledged() = mounted { root ->
        onNodeWithContentDescription("Explore").performClick()
        onNodeWithText("#topic0").performClick()
        val gate = CompletableDeferred<Unit>()
        pending = gate
        onNodeWithText("Follow").performClick()
        runOnIdle {
            root.assertSavingTwice()
            gate.complete(Unit)
        }
        runOnIdle {
            root.assertNoQueuedExit()
            assertEquals(listOf("topic0" to true), writes)
        }
    }

    @Test
    fun detailsRetryDoesNotReloadPostsAndExpiredTokenDropsFollow() = mounted {
        failDetails = true
        onNodeWithContentDescription("Explore").performClick()
        onNodeWithText("#topic0").performClick()
        onNodeWithText("Scoped post", substring = true).assertIsDisplayed()
        runOnIdle { failDetails = false }
        onNodeWithText("Retry").performClick()
        val gate = CompletableDeferred<Unit>()
        pending = gate
        val follow = onNodeWithText("Follow")
        val captured = follow.action()
        follow.performClick()
        follow.assertIsNotEnabled()
        runOnIdle {
            captured()
            account.token = "replacement"
            gate.complete(Unit)
            captured()
        }
        onNodeWithText("Unfollow").assertDoesNotExist()
        onNodeWithText("Retry").assertDoesNotExist()
        runOnIdle {
            assertEquals(listOf("topic0"), timelines)
            assertEquals(listOf("topic0", "topic0"), details)
            assertEquals(listOf("topic0" to true), writes)
        }
    }

    @Test
    fun delayedTagSuccessCannotReplaceAnotherSessionsTimeline() = delayedTimeline(false)

    @Test
    fun delayedUnauthorizedDoesNotLogOutReplacement() = delayedTimeline(true)

    private fun delayedTimeline(unauthorized: Boolean) = mounted {
        val gate = CompletableDeferred<Unit>()
        timelineGate = gate
        onNodeWithContentDescription("Explore").performClick()
        onNodeWithText("#topic0").performClick()
        onNodeWithText("Follow").assertIsDisplayed()
        runOnIdle {
            assertEquals(listOf("topic0"), timelines)
            account.token = "replacement"
            if (unauthorized) gate.completeExceptionally(com.sedsoftware.tackle.domain.TackleException.RemoteServerException(null, 401, null))
            else gate.complete(Unit)
        }
        onNodeWithText("Scoped post", substring = true).assertDoesNotExist()
        onNodeWithText("Retry").assertDoesNotExist()
        onNodeWithContentDescription("Close screen").assertIsDisplayed()
        runOnIdle { assertEquals("replacement", account.token) }
    }

    @Test
    fun narrowEnglishFollowedNameKeepsSpaceForLargestTotal() = largestTotal(false)

    @Test
    fun narrowRussianFollowedNameKeepsSpaceForLargestTotal() = largestTotal(true)

    private fun largestTotal(ru: Boolean) = mounted(sheet = true, locale = if (ru) Locale.forLanguageTag("ru") else Locale.ENGLISH) {
        val name = "NaturePhotographyAndMountainTrails"
        topics = listOf(topic.copy(name = name, following = true, history = days.mapIndexed { index, day ->
            day.copy(uses = if (index == 0) Long.MAX_VALUE.toString() else "0")
        }))
        onNodeWithContentDescription(if (ru) "Профиль" else "Profile").performClick()
        onNodeWithText(if (ru) "Подписки на теги" else "Followed hashtags").performScrollTo().performClick()
        val title = onNodeWithText("#$name", useUnmergedTree = true).assertIsDisplayed().getUnclippedBoundsInRoot()
        val total = onNodeWithText("9 223 372 036 854 775 807", useUnmergedTree = true).assertIsDisplayed().getUnclippedBoundsInRoot()
        assertTrue(title.right - title.left >= 100.dp && title.right < total.left)
        assertTrue(total.right <= 320.dp)
    }

    @Test
    fun fullSummaryRemainsExpandedWhenFollowOmitsWeek() {
        topics = listOf(topic.copy(history = days))
        omitWeek = true
        mounted(locale = Locale.forLanguageTag("ru"), wrap = { content ->
            CompositionLocalProvider(LocalDensity provides Density(1f, 1.6f)) {
                Box(Modifier.wrapContentSize().width(380.dp)) { content() }
            }
        }) {
            onNodeWithContentDescription("Обзор").performClick()
            onNodeWithText("#горы").performClick()
            val header = onNodeWithTag("tag.expanded")
            val height = header.getUnclippedBoundsInRoot()
            onNodeWithText("Подписаться").performClick()
            onNodeWithText("Отписаться").assertIsDisplayed()
            onNodeWithText("21 публикация за 7 дней").assertIsDisplayed()
            assertEquals(height, header.getUnclippedBoundsInRoot())
        }
    }

    @Test
    fun confirmedRemovalFocusesNeighborThenEmptyList() = mounted {
        topics = listOf(topic.copy(name = "first", following = true, history = days), topic.copy(name = "last", following = true))
        onNodeWithContentDescription("Profile").performClick()
        onNodeWithText("Followed hashtags").performScrollTo().performClick()
        onNodeWithText("Posts in 7 days").assertIsDisplayed()
        onNodeWithText("#first").performClick()
        failSave = true
        onNodeWithText("Unfollow").performClick()
        onNodeWithText("Unfollow").assertIsDisplayed()
        failSave = false
        onNodeWithText("Retry").performClick()
        onNodeWithText("Follow").assertIsDisplayed()
        onNodeWithContentDescription("Close screen").performClick()
        onNodeWithText("Posts in 7 days").assertDoesNotExist()
        onNodeWithTag("tags.row.last").assertIsFocused().key(Key.Enter)
        onNodeWithText("Unfollow").performClick()
        onNodeWithContentDescription("Close screen").performClick()
        onNodeWithTag("tags.empty").assertIsFocused()
        onNodeWithText("Open a hashtag to follow it here.").assertIsDisplayed()
        runOnIdle { assertEquals(listOf("first" to false, "first" to false, "last" to false), writes) }
    }

    @Test
    fun russianOneLabelBoundaryStaysExpandedAcrossFailureAndSuccess() {
        topics = listOf(topic)
        val wide = mutableStateOf(false)
        mounted(locale = Locale.forLanguageTag("ru"), dark = true, wrap = { content ->
            MulberryTheme {
                CompositionLocalProvider(LocalDensity provides Density(1f, 1.6f)) {
                    val measure = rememberTextMeasurer()
                    val style = compactButtonStyle()
                    val title = measure.measure("#горы", MaterialTheme.typography.titleMedium).size.width
                    val follow = measure.measure("Подписаться", style).size.width
                    val unfollow = measure.measure("Отписаться", style).size.width
                    check(follow > unfollow)
                    // 48 Back + 4 + 4 gaps + 8 end + 24 button padding. Only the shorter label fits.
                    val boundary = 88 + title + (follow + unfollow) / 2
                    Box(Modifier.wrapContentSize().width(if (wide.value) 480.dp else boundary.dp)) { content() }
                }
            }
        }) {
            onNodeWithContentDescription("Обзор").performClick()
            onNodeWithText("#горы").performClick()
            val header = onNodeWithTag("tag.expanded")
            val height = header.getUnclippedBoundsInRoot().let { it.bottom - it.top }
            failSave = true
            onNodeWithText("Подписаться").requestFocus().key(Key.Enter)
            onNodeWithText("Подписаться").assertIsDisplayed()
            failSave = false
            onNodeWithText("Повторить").performClick()
            onNodeWithText("Отписаться").assertIsDisplayed()
            assertEquals(height, header.getUnclippedBoundsInRoot().let { it.bottom - it.top })
            runOnIdle { wide.value = true }
            onNodeWithTag("tag.compact").assertIsDisplayed()
            runOnIdle { assertEquals(listOf(topic.name to true, topic.name to true), writes) }
        }
    }
}

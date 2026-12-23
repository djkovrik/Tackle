@file:Suppress("MagicNumber")

package com.sedsoftware.tackle.compose

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class FeaturedTagsNavigationTest : AlertsHttpSession() {
    @Test
    fun participantFeaturedTagPagesWithinAuthorAndReturnsToSameProfile() {
        val route = "GET /api/v2/notifications"
        val notification = groups(listOf(group("91", "mention", 42)), listOf(status(42)))
        val profile = "GET /api/v1/accounts/2"
        val posts = "$profile/statuses"
        val author = account().replace("\"acct\":\"user2\"", "\"acct\":\"user2@remote.example\"")
        replies[route] = { Reply(notification) }
        replies["$route/mention"] = { Reply(notification) }
        replies["$route/mention/accounts"] = { Reply("[$author]") }
        replies[profile] = { Reply(author) }
        replies["$profile/featured_tags"] = { Reply("""[{"id":"87","name":"Kotlin"}]""") }
        replies[posts] = {
            if ("tagged=" !in calls.last { it.startsWith(posts) }) Reply("[]")
            else if (calls.count { it.startsWith(posts) && "tagged=" in it } == 1) {
                Reply("[${status(35).replace(account(), author)}]", link = """<https://example.org/?max_id=007>; rel="next"""")
            } else {
                Reply("[${status(6).replace(account(), author)}]")
            }
        }

        withAlerts {
            click("alerts-details-mention")
            click("alerts-participant-2")
            waitUntil(timeoutMillis = timeoutMs) { onAllNodes(hasText("#Kotlin")).fetchSemanticsNodes().isNotEmpty() }
            onNodeWithText("#Kotlin").performScrollTo().performClick()
            waitUntil(timeoutMillis = timeoutMs) { calls.count { it.startsWith(posts) && "tagged=" in it } >= 2 }
            waitUntil(timeoutMillis = timeoutMs) { onAllNodes(hasText("Post 6", substring = true)).fetchSemanticsNodes().isNotEmpty() }
            onNodeWithText("#Kotlin").assertIsDisplayed()
            onNodeWithText("Post 35", substring = true).assertIsDisplayed()
            onNodeWithText("Post 6", substring = true).assertIsDisplayed()
            val queries = calls.filter { it.startsWith(posts) && "tagged=" in it }.map { it.substringAfter('?').split('&') }
            assertEquals(2, queries.size)
            assertTrue(queries.all { "tagged=Kotlin" in it })
            assertTrue(queries.first().none { it.startsWith("max_id=") })
            assertTrue("max_id=007" in queries.last())
            assertTrue(calls.none { it.startsWith("GET /api/v1/timelines/tag/") })

            onNodeWithContentDescription("Close screen").performClick()
            onNodeWithContentDescription("Profile actions").assertIsDisplayed()
            onNodeWithText("@user2@remote.example").performScrollTo().assertIsDisplayed()
            onNodeWithText("#Kotlin").performScrollTo().assertIsDisplayed()
            assertEquals(1, calls.count { it == profile })
        }
    }
}

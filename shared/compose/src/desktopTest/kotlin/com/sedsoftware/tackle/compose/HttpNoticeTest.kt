package com.sedsoftware.tackle.compose

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.text.BasicText
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.runComposeUiTest
import com.sedsoftware.tackle.compose.core.exceptionToString
import com.sedsoftware.tackle.compose.core.feedErrorMessage
import com.sedsoftware.tackle.domain.TackleException.RemoteServerException
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.getSystemResourceEnvironment
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.common_error_rate_limit
import tackle.shared.compose.generated.resources.common_error_rate_limit_seconds
import tackle.shared.compose.generated.resources.common_error_server
import tackle.shared.compose.generated.resources.common_error_server_unavailable
import tackle.shared.compose.generated.resources.feed_failure_reason
import tackle.shared.compose.generated.resources.feed_page_failure
import java.net.HttpURLConnection.HTTP_BAD_GATEWAY
import java.net.HttpURLConnection.HTTP_FORBIDDEN
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class HttpNoticeTest {
    @Test
    fun rateLimitOnlyShowsAWaitForPositiveSeconds() = runBlocking {
        val environment = getSystemResourceEnvironment()
        val timed = RemoteServerException(null, 429, null, retryAfter = " 30 ")
        val wait = getString(environment, Res.string.common_error_rate_limit_seconds, 30)
        assertEquals(wait, environment.exceptionToString(timed))

        val generic = getString(environment, Res.string.common_error_rate_limit)
        listOf(null, "Wed, 21 Oct 2015 07:28:00 GMT", "later", "+1", "0", "2147483648").forEach { header ->
            val error = RemoteServerException(null, 429, null, retryAfter = header)
            assertEquals(generic, environment.exceptionToString(error), "Retry-After: $header")
        }
    }

    @Test
    fun onlyServerFailuresUseTheUnavailableNotice() = runBlocking {
        val environment = getSystemResourceEnvironment()
        SERVER_ERROR_CODES.forEach { code ->
            val error = RemoteServerException(null, code, null, retryAfter = "30")
            val unavailable = getString(environment, Res.string.common_error_server_unavailable, code)
            assertEquals(unavailable, environment.exceptionToString(error))
        }
        val forbidden = RemoteServerException(null, 403, null)
        val fallback = getString(environment, Res.string.common_error_server)
        assertEquals("$fallback: 403", environment.exceptionToString(forbidden))
    }

    @Test
    fun feedUsesTheLocalFallbackUnlessThereIsASpecificServerNotice() = runComposeUiTest {
        setContent {
            Column {
                val limited = RemoteServerException(null, 429, null, retryAfter = "30")
                BasicText(feedErrorMessage(limited, Res.string.feed_failure_reason))
                BasicText(feedErrorMessage(RemoteServerException(null, HTTP_BAD_GATEWAY, null), Res.string.feed_failure_reason))
                BasicText(feedErrorMessage(RemoteServerException(null, HTTP_FORBIDDEN, null), Res.string.feed_page_failure))
                BasicText(feedErrorMessage(null, Res.string.feed_failure_reason))
            }
        }
        val expected = runBlocking {
            listOf(
                getString(Res.string.common_error_rate_limit_seconds, 30),
                getString(Res.string.common_error_server_unavailable, 502),
                getString(Res.string.feed_page_failure),
                getString(Res.string.feed_failure_reason),
            )
        }
        expected.forEach { onNodeWithText(it).assertExists() }
    }

    private companion object {
        val SERVER_ERROR_CODES = 500..599
    }
}

package com.sedsoftware.tackle.editor.domain

import kotlinx.coroutines.flow.first
import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isNotEmpty
import assertk.assertions.isTrue
import com.sedsoftware.tackle.domain.TackleException
import com.sedsoftware.tackle.domain.model.NewStatusBundle
import com.sedsoftware.tackle.domain.model.SearchRequestBundle
import com.sedsoftware.tackle.editor.EditorComponentGateways
import com.sedsoftware.tackle.editor.Instances
import com.sedsoftware.tackle.editor.Responses
import com.sedsoftware.tackle.editor.model.EditorInputHintRequest
import com.sedsoftware.tackle.editor.stubs.EditorComponentToolsStub
import dev.mokkery.answering.returns
import dev.mokkery.answering.throws
import dev.mokkery.everySuspend
import dev.mokkery.matcher.any
import dev.mokkery.mock
import dev.mokkery.verifySuspend
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.Clock.System
import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlin.test.Test

class EditorManagerTest {

    private var nowProviderStub: Instant = System.now()

    private val api: EditorComponentGateways.Api = mock {
        everySuspend { getServerEmojis() } returns Responses.emojis
        everySuspend { sendFile(any(), any(), onAccepted = any()) } returns Responses.buildAttachmentResponse(null, null)
        everySuspend { search(any()) } returns Responses.searchResponseDefault
        everySuspend { sendStatus(any()) } returns Responses.statusNormal
        everySuspend { sendStatusScheduled(any()) } returns Responses.statusScheduled
        everySuspend { updateFile(any(), any(), any()) } returns Responses.buildAttachmentResponse(null, null)
        everySuspend { getFile(any()) } returns Responses.buildAttachmentResponse(null, null)
    }

    private val database: EditorComponentGateways.Database = mock {
        everySuspend { cacheServerEmojis(any()) } returns Unit
        everySuspend { observeCachedEmojis() } returns flowOf(Instances.customEmojiList.groupBy { it.category })
        everySuspend { findEmojis(any()) } returns flowOf(Instances.customEmojiList)
        everySuspend { getCachedInstanceInfo() } returns flowOf(Instances.instanceInfo)
    }

    private val tools: EditorComponentGateways.Tools = EditorComponentToolsStub()

    private val manager: EditorManager = EditorManager(
        api = api,
        database = database,
        tools = tools,
        nowInstantProvider = { nowProviderStub },
        timeZoneProvider = { TimeZone.UTC },
    )

    @Test
    fun `getCachedInstanceInfo should return instance info`() = runTest {
        // given
        val config = Instances.instanceInfo.config.copy(mastodonApiVersion = 99, translationEnabled = false)
        everySuspend { database.getCachedInstanceInfo() } returns flowOf(Instances.instanceInfo.copy(config = config))
        // when
        val result = manager.getCachedInstanceInfo().first()
        // then
        assertThat(result.domain).isNotEmpty()
        assertThat(result.config).isEqualTo(config)
    }

    @Test
    fun `searchForAccounts should return accounts successfully`() = runTest {
        // given
        val query = "query"
        // when
        val result = manager.searchForAccounts(query)
        verifySuspend { api.search(SearchRequestBundle(query, "accounts", resolve = false, limit = 10)) }
        // then
        assertThat(result.isSuccess).isTrue()
        assertThat(result.getOrThrow()).isNotEmpty()
    }

    @Test
    fun `searchForAccounts should return failure on api error`() = runTest {
        // given
        val query = "query"
        everySuspend { api.search(any()) } throws IllegalStateException("Test")
        // when
        val result = manager.searchForAccounts(query)
        // then
        assertThat(result.isSuccess).isFalse()
        assertThat(result.isFailure).isTrue()
    }

    @Test
    fun `observing emoji hints returns matching codes`() = runTest {
        // given
        val query = "query"
        // when
        val result = manager.observeHints(EditorInputHintRequest.Emojis(":$query")).first()
        assertThat(result).isNotEmpty()
    }

    @Test
    fun `searchForHashTags should return accounts successfully`() = runTest {
        // given
        val query = "query"
        // when
        val result = manager.searchForHashTags(query)
        verifySuspend { api.search(SearchRequestBundle(query, "hashtags", excludeUnreviewed = true, limit = 10)) }
        // then
        assertThat(result.isSuccess).isTrue()
        assertThat(result.getOrThrow()).isNotEmpty()
    }

    @Test
    fun `searchForHashTags should return failure on api error`() = runTest {
        // given
        val query = "query"
        everySuspend { api.search(any()) } throws IllegalStateException("Test")
        // when
        val result = manager.searchForHashTags(query)
        // then
        assertThat(result.isSuccess).isFalse()
        assertThat(result.isFailure).isTrue()
    }

    @Test
    fun `checkForInputHint should skip sequences with no marker`() = runTest {
        // given
        val text = "This is some text here"
        val results = mutableListOf<EditorInputHintRequest>()
        // when
        for (index in text.indices) {
            results.add(manager.checkForInputHint(text, index to index))
        }
        // then
        assertThat(results.count { it !is EditorInputHintRequest.None }).isEqualTo(0)
    }

    @Test
    fun `checkForInputHint should skip too short sequences`() {
        // given
        val text1 = "This is some text: more :t and : two"
        val text2 = "#a"
        val text3 = "@"
        val results = mutableListOf<EditorInputHintRequest>()
        // when
        results.add(manager.checkForInputHint(text1, 13 to 13))
        results.add(manager.checkForInputHint(text1, 14 to 14))
        results.add(manager.checkForInputHint(text1, 15 to 15))
        results.add(manager.checkForInputHint(text1, 16 to 16))
        results.add(manager.checkForInputHint(text1, 17 to 17))
        results.add(manager.checkForInputHint(text1, 18 to 18))
        results.add(manager.checkForInputHint(text1, 24 to 24))
        results.add(manager.checkForInputHint(text1, 25 to 25))
        results.add(manager.checkForInputHint(text1, 26 to 26))
        results.add(manager.checkForInputHint(text1, 31 to 31))
        results.add(manager.checkForInputHint(text1, 32 to 32))
        results.add(manager.checkForInputHint(text2, 0 to 0))
        results.add(manager.checkForInputHint(text2, 1 to 1))
        results.add(manager.checkForInputHint(text2, 2 to 2))
        results.add(manager.checkForInputHint(text3, 0 to 0))
        results.add(manager.checkForInputHint(text3, 1 to 1))
        // then
        assertThat(results.count { it !is EditorInputHintRequest.None }).isEqualTo(0)
    }

    @Test
    fun queriesUseTwoCharactersBeforeCollapsedCaretAndIgnoreTokenSuffix() {
        for (prefix in listOf("", "Some text (", "🌿 ")) {
            for (word in listOf("@abc", ":abc:", "#абв")) {
                val text = prefix + word + ", more"
                for (offset in 0..word.length + 2) {
                    val caret = prefix.length + offset
                    val expected = expectedHint(word, offset)
                    assertThat(manager.checkForInputHint(text, caret to caret)).isEqualTo(expected)
                }
            }
        }
    }

    private fun expectedHint(word: String, offset: Int) = when {
        offset !in 3..4 -> EditorInputHintRequest.None
        word.startsWith('@') -> EditorInputHintRequest.Accounts(word.take(offset))
        word.startsWith(':') -> EditorInputHintRequest.Emojis(word.take(offset))
        else -> EditorInputHintRequest.HashTags(word.take(offset))
    }

    @Test
    fun queryExcludesEmailLinksWhitespaceAndSelection() {
        for (text in listOf("user@me", "https://example.org/@me", "https://example.org/#go", "@mi.", "#го ", ":mo:", "a:bc")) {
            assertThat(manager.checkForInputHint(text, text.length to text.length)).isEqualTo(EditorInputHintRequest.None)
        }
        assertThat(manager.checkForInputHint("@mi", 1 to 3)).isEqualTo(EditorInputHintRequest.None)
        assertThat(manager.checkForInputHint("@mi@ex.org", 6 to 6)).isEqualTo(EditorInputHintRequest.Accounts("@mi@ex"))
    }

    @Test
    fun `sendStatus should send normal status if date is not scheduled`() = runTest {
        // given
        val bundle = NewStatusBundle.Builder()
            .status("Status text")
            .build()

        // when
        val response = manager.sendStatus(bundle)
        // then
        assertThat(response.isSuccess).isTrue()
        assertThat(response.getOrThrow()).isEqualTo(Responses.statusNormal)
    }

    @Test
    fun `sendStatus should send scheduled status exactly five minutes ahead`() = runTest {
        // given
        val timeZone: TimeZone = TimeZone.UTC
        val now: LocalDateTime = LocalDateTime.parse("2024-08-12T12:34:00")
        val scheduled: LocalDateTime = LocalDateTime.parse("2024-08-12T12:39:00")
        val scheduledMillis: Long = scheduled.toInstant(timeZone).toEpochMilliseconds()
        val bundle = NewStatusBundle.Builder()
            .status("Status text")
            .scheduledAtDate(scheduledMillis)
            .scheduledAtHour(scheduled.hour)
            .scheduledAtMinute(scheduled.minute)
            .build()
        // when
        nowProviderStub = now.toInstant(timeZone)
        val response = manager.sendScheduledStatus(bundle)
        // then
        assertThat(response.isSuccess).isTrue()
        assertThat(response.getOrThrow()).isEqualTo(Responses.statusScheduled)
    }

    @Test
    fun `sendStatus should throw an exception if date is under five minutes`() = runTest {
        // given
        val timeZone: TimeZone = TimeZone.UTC
        val now: LocalDateTime = LocalDateTime.parse("2024-08-12T12:34:00")
        val scheduled: LocalDateTime = LocalDateTime.parse("2024-08-12T12:38:00")
        val scheduledMillis: Long = scheduled.toInstant(timeZone).toEpochMilliseconds()
        val bundle = NewStatusBundle.Builder()
            .status("Status text")
            .scheduledAtDate(scheduledMillis)
            .scheduledAtHour(scheduled.hour)
            .scheduledAtMinute(scheduled.minute)
            .build()
        // when
        nowProviderStub = now.toInstant(timeZone)
        val response = manager.sendScheduledStatus(bundle)
        // then
        assertThat(response.isSuccess).isFalse()
        assertThat(response.isFailure).isTrue()
        assertThat(response.exceptionOrNull()).isEqualTo(TackleException.ScheduleDateTooShort)
    }
}

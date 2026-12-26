package com.sedsoftware.tackle.editor.store

import com.sedsoftware.tackle.domain.model.type.StatusVisibility
import assertk.assertThat
import assertk.assertions.hasClass
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isGreaterThan
import assertk.assertions.isNotEmpty
import assertk.assertions.isNotEqualTo
import assertk.assertions.isTrue
import com.arkivanov.mvikotlin.core.store.Store
import com.arkivanov.mvikotlin.main.store.DefaultStoreFactory
import com.sedsoftware.tackle.domain.TackleException
import com.sedsoftware.tackle.domain.model.NewStatusBundle
import com.sedsoftware.tackle.domain.model.UserPreferences
import com.sedsoftware.tackle.editor.EditorComponentGateways
import com.sedsoftware.tackle.editor.Instances
import com.sedsoftware.tackle.domain.model.Instance
import com.sedsoftware.tackle.editor.Responses
import com.sedsoftware.tackle.editor.domain.EditorManager
import com.sedsoftware.tackle.editor.model.EditorInputHintRequest
import com.sedsoftware.tackle.editor.stubs.EditorComponentToolsStub
import com.sedsoftware.tackle.utils.test.StoreTest
import dev.mokkery.answering.returns
import dev.mokkery.answering.throws
import dev.mokkery.everySuspend
import dev.mokkery.matcher.any
import dev.mokkery.matcher.matching
import dev.mokkery.mock
import dev.mokkery.verify.VerifyMode.Companion.exactly
import dev.mokkery.verifySuspend
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test

internal abstract class EditorStoreSession : StoreTest<EditorStore.Intent, EditorStore.State, EditorStore.Label>() {

    protected var nowProviderStub: Instant = Instant.parse("2024-08-12T12:34:56Z")
    protected var zone: TimeZone = TimeZone.UTC
    protected var active = true

    protected val api: EditorComponentGateways.Api = mock {
        everySuspend { getServerEmojis() } returns Responses.emojis
        everySuspend { sendFile(any(), any(), onAccepted = any()) } returns Responses.buildAttachmentResponse(null, null)
        everySuspend { search(any()) } returns Responses.searchResponseDefault
        everySuspend { sendStatus(any()) } returns Responses.statusNormal
        everySuspend { sendStatusScheduled(any()) } returns Responses.statusScheduled
        everySuspend { updateFile(any(), any(), any()) } returns Responses.buildAttachmentResponse(null, null)
        everySuspend { getFile(any()) } returns Responses.buildAttachmentResponse(null, null)
    }

    protected val database: EditorComponentGateways.Database = mock {
        everySuspend { cacheServerEmojis(any()) } returns Unit
        everySuspend { observeCachedEmojis() } returns flowOf(Instances.customEmojiList.groupBy { it.category })
        everySuspend { findEmojis(any()) } returns flowOf(Instances.customEmojiList)
        everySuspend { getCachedInstanceInfo() } returns flowOf(Instances.instanceInfo)
    }

    private val tools: EditorComponentGateways.Tools = EditorComponentToolsStub()

    protected val manager: EditorManager = EditorManager(
        api = api,
        database = database,
        tools = tools,
        nowInstantProvider = { nowProviderStub },
        timeZoneProvider = { zone },
    )

    @BeforeTest
    fun beforeTest() {
        setUp()
    }

    @AfterTest
    fun afterTest() {
        tearDown()
    }

    override fun createStore(): Store<EditorStore.Intent, EditorStore.State, EditorStore.Label> =
        EditorStoreProvider(
            storeFactory = DefaultStoreFactory(),
            manager = manager,
            mainContext = Dispatchers.Unconfined,
            ioContext = Dispatchers.Unconfined,
            currentSession = { active },
        ).create(autoInit = false)
}

internal class EditorStoreTest : EditorStoreSession() {
    @Test
    fun openEmojiHintsFollowCacheChangesWithoutAnotherKeystroke() = runTest {
        val moon = Instances.emoji.copy(shortcode = "moon")
        val cache = MutableStateFlow<List<com.sedsoftware.tackle.domain.model.CustomEmoji>>(emptyList())
        everySuspend { database.findEmojis("mo") } returns cache
        store.init()
        store.accept(EditorStore.Intent.OnTextInput(":mo", 3 to 3))
        assertThat(store.state.suggestions).isEmpty()
        cache.value = listOf(moon)
        val stale = store.state.suggestions.single()
        cache.value = emptyList()
        assertThat(store.state.suggestions).isEmpty()
        store.accept(EditorStore.Intent.OnInputHintSelected(stale))
        assertThat(store.state.statusText).isEqualTo(":mo")
        assertThat(store.state.statusTextSelection).isEqualTo(3 to 3)
        cache.value = listOf(moon)
        store.accept(EditorStore.Intent.OnInputHintSelected(store.state.suggestions.single()))
        assertThat(store.state.statusText).isEqualTo(":moon:")
        assertThat(cache.subscriptionCount.value).isEqualTo(0)
    }

    @Test
    fun storeRechecksMediaCapacityBeforeChoosingEitherGateway() = runTest {
        val cache = MutableStateFlow(Instances.instanceInfo)
        everySuspend { database.getCachedInstanceInfo() } returns cache
        store.init()
        store.accept(EditorStore.Intent.FetchCachedInstanceInfo)
        val cap = Instance.Config.Statuses(maxCharacters = 500, maxMediaAttachments = 2)
        cache.value = Instances.instanceInfo.copy(config = Instances.instanceConfig.copy(statuses = cap))
        val three = NewStatusBundle.Builder().mediaIds(listOf("one", "two", "three")).build()
        store.accept(EditorStore.Intent.SendStatus(three))
        store.accept(EditorStore.Intent.SendStatus(three.copy(scheduledAt = Instant.parse("2100-01-01T12:00:00Z"))))
        verifySuspend(exactly(0)) { api.sendStatus(any()) }
        verifySuspend(exactly(0)) { api.sendStatusScheduled(any()) }
        val two = three.copy(mediaIds = listOf("one", "three"))
        store.accept(EditorStore.Intent.SendStatus(two))
        verifySuspend(exactly(1)) { api.sendStatus(two) }
    }

    @Test
    fun storeRechecksLivePollLimitsBeforeChoosingEitherGateway() = runTest {
        val cache = MutableStateFlow(Instances.instanceInfo)
        everySuspend { database.getCachedInstanceInfo() } returns cache
        store.init()
        store.accept(EditorStore.Intent.FetchCachedInstanceInfo)
        val config = Instances.instanceConfig
        val four = NewStatusBundle.Builder().status("When?").pollOptions(listOf("A", "B", "C", "D")).pollExpiresIn(600).build()
        cache.value = Instances.instanceInfo.copy(config = config.copy(polls = config.polls.copy(maxOptions = 3)))
        val valid = four.copy(pollOptions = listOf("A", "B", "C"))
        val bad = listOf(
            four, valid.copy(pollOptions = listOf("A")), valid.copy(pollOptions = listOf("A", " ")),
            valid.copy(pollOptions = listOf("A", "x".repeat(51))), valid.copy(pollExpiresIn = 0),
            valid.copy(pollExpiresIn = 601), valid.copy(mediaIds = listOf("photo")), valid.copy(pollOptions = emptyList()),
        )
        for (bundle in bad) {
            store.accept(EditorStore.Intent.SendStatus(bundle))
            store.accept(EditorStore.Intent.SendStatus(bundle.copy(scheduledAt = Instant.parse("2100-01-01T12:00:00Z"))))
            assertThat(store.state.sendingActive).isFalse()
        }
        verifySuspend(exactly(0)) { api.sendStatus(any()) }
        verifySuspend(exactly(0)) { api.sendStatusScheduled(any()) }
        store.accept(EditorStore.Intent.SendStatus(valid))
        verifySuspend(exactly(1)) { api.sendStatus(valid) }
    }

    @Test
    fun directMediaRequiresTheCurrentBodyAndRevisionEvenWhenAnAddressReturns() = runTest {
        store.init()
        store.accept(EditorStore.Intent.FetchCachedInstanceInfo)
        val body = "@jo hello"
        val media = NewStatusBundle.Builder().visibility(StatusVisibility.DIRECT).mediaIds(listOf("uploaded")).status(body).build()
        store.accept(EditorStore.Intent.OnTextInput(body, 0 to 0))
        val previous = EditorStore.Intent.SendStatus(media, store.state.textRevision)
        for (other in listOf("", "me@example.org https://example.org/#@hidden", "@lee hello")) {
            store.accept(EditorStore.Intent.OnTextInput(other, 0 to 0))
            store.accept(previous)
            store.accept(EditorStore.Intent.SendStatus(media, store.state.textRevision))
            if (other != "@lee hello") store.accept(EditorStore.Intent.SendStatus(media.copy(status = other), store.state.textRevision))
            assertThat(store.state.sendingActive).isFalse()
        }
        store.accept(EditorStore.Intent.OnTextInput(body, 0 to 0))
        store.accept(previous)
        verifySuspend(exactly(0)) { api.sendStatus(any()) }
        store.accept(EditorStore.Intent.SendStatus(media, store.state.textRevision))
        verifySuspend(exactly(1)) { api.sendStatus(media) }
    }

    @Test
    fun ambiguousRecipientWithMediaCannotBeDeliveredNowOrScheduled() = runTest {
        store.init()
        store.accept(EditorStore.Intent.FetchCachedInstanceInfo)
        for (scheduled in listOf(false, true)) {
            if (scheduled) {
                store.accept(EditorStore.Intent.OpenSchedule)
                val request = checkNotNull(store.state.scheduleRequest)
                store.accept(EditorStore.Intent.ApplySchedule(request, LocalDateTime.parse("2100-01-01T12:00")))
            }
            for (part in listOf("@@alex", "@alex@", "https://example.org/#@alex", "name++@example.org", "name!@example.org")) {
                val text = "@jo private $part"
                store.accept(EditorStore.Intent.OnTextInput(text, 1 to 4))
                val builder = NewStatusBundle.Builder().visibility(StatusVisibility.DIRECT).status(text).mediaIds(listOf("lake"))
                if (scheduled) builder.scheduledAt(Instant.parse("2100-01-01T12:00:00Z"))
                store.accept(EditorStore.Intent.SendStatus(builder.build(), store.state.textRevision))
                assertThat(store.state.statusText).isEqualTo(text)
                assertThat(store.state.sendingActive).isFalse()
            }
        }
        verifySuspend(exactly(0)) { api.sendStatus(any()) }
        verifySuspend(exactly(0)) { api.sendStatusScheduled(any()) }
    }

    @Test
    fun directSubmissionChecksActualRecipientInBothPayloads() = runTest {
        store.init()
        store.accept(EditorStore.Intent.FetchCachedInstanceInfo)
        val text = "@real draft"
        store.accept(EditorStore.Intent.OnTextInput(text, 1 to 4))
        val direct = NewStatusBundle.Builder().visibility(StatusVisibility.DIRECT).status(text).build()
        val scheduled = direct.copy(scheduledAt = Instant.parse("2100-01-01T12:00:00Z"))
        for (request in listOf(direct, scheduled)) {
            for (invalid in listOf("No mention", "mail@example.org", "@", "@jo@", "https://example.org/@jo")) {
                store.accept(EditorStore.Intent.SendStatus(request.copy(status = invalid), store.state.textRevision))
                assertThat(store.state.sendingActive).isFalse()
                assertThat(store.state.statusTextSelection).isEqualTo(1 to 4)
                assertThat(store.state.statusText).isEqualTo(text)
            }
        }
        verifySuspend(exactly(0)) { api.sendStatus(any()) }
        verifySuspend(exactly(0)) { api.sendStatusScheduled(any()) }
        store.accept(EditorStore.Intent.OpenSchedule)
        store.accept(EditorStore.Intent.ApplySchedule(checkNotNull(store.state.scheduleRequest), LocalDateTime.parse("2100-01-01T12:00")))
        store.accept(EditorStore.Intent.SendStatus(scheduled, store.state.textRevision))
        verifySuspend(exactly(1)) { api.sendStatusScheduled(scheduled) }
    }

    @Test
    fun mastodon45LengthBoundariesKeepTheOriginalDraft() = runTest {
        store.init()
        store.accept(EditorStore.Intent.FetchCachedInstanceInfo)
        val prefix = "a".repeat(476)
        val url = "http://" + "b".repeat(30) + ".com/example"
        val long = "http://example.com/valid?" + "#foo?".repeat(1000)
        for ((text, weight) in listOf(
            "$prefix $url" to 500, prefix + url to prefix.length + url.length, long to long.length,
            "@alice@" + "b".repeat(500) + ".com" to 511, "a".repeat(475) + " @alice@" + "b".repeat(30) + ".com" to 482,
            "🏳️‍⚧️".repeat(500) to 500, "✨".repeat(500) to 500, "x".repeat(500) + " " to 500,
        )) {
            store.accept(EditorStore.Intent.OnTextInput(text, 1 to 1))
            assertThat(store.state.statusCharactersLeft).isEqualTo(store.state.statusCharactersLimit - weight)
            assertThat(store.state.statusText).isEqualTo(text)
        }
        store.accept(EditorStore.Intent.WarningChanged("  y  "))
        assertThat(store.state.statusCharactersLeft).isEqualTo(store.state.statusCharactersLimit - 501)
    }

    @Test
    fun serverDefaultsOnlySeedANewDraft() = runTest {
        val config = Instances.instanceConfig.copy(mastodonApiVersion = 7)
        everySuspend { database.getCachedInstanceInfo() } returns flowOf(Instances.instanceInfo.copy(config = config))
        val configured = EditorStoreProvider(
            storeFactory = DefaultStoreFactory(),
            manager = manager,
            mainContext = Dispatchers.Unconfined,
            ioContext = Dispatchers.Unconfined,
            preferences = UserPreferences(sensitive = true, quoteApprovalPolicy = "nobody"),
        ).create()
        try {
            configured.accept(EditorStore.Intent.FetchCachedInstanceInfo)
            assertThat(configured.state.sensitive).isTrue()
            assertThat(configured.state.quoteApprovalPolicy).isEqualTo("nobody")
            assertThat(configured.state.policySelected).isFalse()
            configured.accept(EditorStore.Intent.OnQuotePolicySelected(null))
            configured.accept(EditorStore.Intent.FetchCachedInstanceInfo)
            assertThat(configured.state.quoteApprovalPolicy).isEqualTo(null)
        } finally {
            configured.dispose()
        }
    }

    @Test
    fun `quote policy needs support and accepts only documented values or server default`() = runTest {
        store.init()
        store.accept(EditorStore.Intent.OnQuotePolicySelected("public"))
        assertThat(store.state.quoteApprovalPolicy).isEqualTo(null)
        val config = Instances.instanceConfig.copy(mastodonApiVersion = 7)
        everySuspend { database.getCachedInstanceInfo() } returns flowOf(Instances.instanceInfo.copy(config = config))
        store.accept(EditorStore.Intent.FetchCachedInstanceInfo)
        listOf("public", "followers", "nobody", null).forEach { policy ->
            store.accept(EditorStore.Intent.OnQuotePolicySelected(policy))
            store.accept(EditorStore.Intent.OnQuotePolicySelected("unknown"))
            assertThat(store.state.quoteApprovalPolicy).isEqualTo(policy)
            assertThat(store.state.policySelected).isEqualTo(policy != null)
        }
    }

    @Test
    fun `FetchCachedInstanceInfo should call for FetchCachedInstanceInfo`() = runTest {
        // given
        // when
        store.init()
        store.accept(EditorStore.Intent.FetchCachedInstanceInfo)
        // then
        assertThat(store.state.instanceInfo).isEqualTo(Instances.instanceInfo)
    }

    @Test
    fun `error on store init should show error message`() = runTest {
        // given
        everySuspend { database.getCachedInstanceInfo() } throws IllegalStateException("Test")
        // when
        store.init()
        store.accept(EditorStore.Intent.FetchCachedInstanceInfo)
        // then
        assertThat(labels.count { it is EditorStore.Label.ErrorCaught }).isEqualTo(1)
    }

    @Test
    fun openingReadsFreshClockAndZoneWithoutScheduling() = runTest {
        store.init()
        zone = TimeZone.of("Asia/Tokyo")
        nowProviderStub = Instant.parse("2026-12-31T14:55:00Z")
        store.accept(EditorStore.Intent.OpenSchedule)
        val request = checkNotNull(store.state.scheduleRequest)
        assertThat(request.openedAt).isEqualTo(nowProviderStub)
        assertThat(request.zone).isEqualTo(zone)
        assertThat(store.state.schedule).isEqualTo(null)
    }

    @Test
    fun `OnTextInput should update status text and selection`() = runTest {
        // given
        val text = "Some text"
        val selection = text.length to text.length
        // when
        store.init()
        store.accept(EditorStore.Intent.FetchCachedInstanceInfo)
        store.accept(EditorStore.Intent.OnTextInput(text, selection))
        // then
        assertThat(store.state.statusText).isEqualTo(text)
        assertThat(store.state.statusTextSelection).isEqualTo(selection)
        assertThat(store.state.statusCharactersLeft).isEqualTo(store.state.statusCharactersLimit - text.length)
    }

    @Test
    fun oversizedPasteKeepsReversedSelectionAndBlocksSubmissionUntilCorrected() = runTest {
        store.init()
        store.accept(EditorStore.Intent.FetchCachedInstanceInfo)
        val limit = store.state.statusCharactersLimit
        val paste = "абв\n".repeat(limit)
        val selection = paste.length to (limit + 1)
        store.accept(EditorStore.Intent.OnTextInput(paste, selection))
        assertThat(store.state.statusText).isEqualTo(paste)
        assertThat(store.state.statusTextSelection).isEqualTo(selection)
        assertThat(store.state.statusCharactersLeft).isEqualTo(limit - paste.trimEnd().length)

        val exact = "x".repeat(limit - 1) + "😀"
        val over = exact + "!"
        store.accept(EditorStore.Intent.OnTextInput(over, over.length to over.length))
        assertThat(store.state.statusCharactersLeft).isEqualTo(-1)
        val bundle = NewStatusBundle.Builder().status(exact).build()
        store.accept(EditorStore.Intent.SendStatus(bundle))
        assertThat(store.state.statusText).isEqualTo(over)
        assertThat(store.state.sendingActive).isFalse()

        store.accept(EditorStore.Intent.OnTextInput(exact, exact.length to exact.length))
        assertThat(store.state.statusCharactersLeft).isEqualTo(0)
        store.accept(EditorStore.Intent.SendStatus(bundle.copy(status = over)))
        store.accept(EditorStore.Intent.SendStatus(bundle.copy(spoilerText = "!")))
        val scheduled = bundle.copy(status = over, scheduledAt = Instant.parse("2100-01-01T12:00:00Z"))
        store.accept(EditorStore.Intent.SendStatus(scheduled))
        verifySuspend(exactly(0)) { api.sendStatusScheduled(any()) }
        verifySuspend(exactly(0)) { api.sendStatus(any()) }
        assertThat(store.state.pendingSubmission).isEqualTo(null)
        repeat(2) { store.accept(EditorStore.Intent.SendStatus(bundle)) }
        verifySuspend(exactly(1)) { api.sendStatus(bundle) }
    }

    @Test
    fun zeroLimitIsDistinctFromAnUnknownLimit() = runTest {
        store.init()
        store.accept(EditorStore.Intent.OnTextInput("x", 1 to 1))
        assertThat(store.state.statusCharactersLimit).isEqualTo(-1)
        assertThat(store.state.statusCharactersLeft).isEqualTo(-1)
        val config = Instances.instanceConfig
        val zero = config.copy(statuses = Instance.Config.Statuses(maxCharacters = 0, maxMediaAttachments = 1))
        everySuspend { database.getCachedInstanceInfo() } returns flowOf(Instances.instanceInfo.copy(config = zero))
        store.accept(EditorStore.Intent.FetchCachedInstanceInfo)
        assertThat(store.state.statusCharactersLimit).isEqualTo(0)
        assertThat(store.state.statusCharactersLeft).isEqualTo(-1)
        assertThat(store.state.statusText).isEqualTo("x")
        store.accept(EditorStore.Intent.SendStatus(NewStatusBundle.Builder().status("x").build()))
        verifySuspend(exactly(0)) { api.sendStatus(any()) }
        store.accept(EditorStore.Intent.OnTextInput("", 0 to 0))
        assertThat(store.state.statusCharactersLeft).isEqualTo(0)
        val media = NewStatusBundle.Builder().mediaIds(listOf("123")).build()
        store.accept(EditorStore.Intent.SendStatus(media))
        verifySuspend(exactly(1)) { api.sendStatus(media) }
    }

    @Test
    fun serverWeightsDoNotChangeTextOrUtf16CursorOffsets() = runTest {
        val config = Instances.instanceConfig
        val custom = config.copy(statuses = Instance.Config.Statuses(maxCharacters = 30, charactersReservedPerUrl = 20))
        everySuspend { database.getCachedInstanceInfo() } returns flowOf(Instances.instanceInfo.copy(config = custom))
        store.init()
        store.accept(EditorStore.Intent.FetchCachedInstanceInfo)
        // Four graphemes, a newline, @joe, a space, and a URL worth 20.
        val text = "👩🏽‍💻🇬🇧e\u0301😄\n@joe@example.org https://example.org/long/path"
        store.accept(EditorStore.Intent.OnTextInput(text, text.length to text.length))
        assertThat(store.state.statusText).isEqualTo(text)
        assertThat(store.state.statusTextSelection).isEqualTo(text.length to text.length)
        assertThat(store.state.statusCharactersLeft).isEqualTo(0)
        val bundle = NewStatusBundle.Builder().status(text).build()
        store.accept(EditorStore.Intent.SendStatus(bundle))
        verifySuspend(exactly(1)) { api.sendStatus(bundle) }
    }

    @Test
    fun defaultUrlWeightExcludesSentencePunctuationAndEmailIsLiteral() = runTest {
        store.init()
        store.accept(EditorStore.Intent.FetchCachedInstanceInfo)
        val email = "example@domain.org"
        val text = "$email\r\nhttps://example.org/hello!"
        store.accept(EditorStore.Intent.OnTextInput(text, 0 to 0))
        val counted = email.length + 1 + 23 + 1
        assertThat(store.state.statusCharactersLeft).isEqualTo(store.state.statusCharactersLimit - counted)
        assertThat(store.state.statusText).isEqualTo(text)
    }

    @Test
    fun balancedUrlParenthesesAndSurroundingProseHaveDifferentWeights() = runTest {
        store.init()
        store.accept(EditorStore.Intent.FetchCachedInstanceInfo)
        val prefix = "x".repeat(store.state.statusCharactersLimit - 26)
        val exact = "$prefix (https://example.org/page_(section))"
        store.accept(EditorStore.Intent.OnTextInput(exact, 0 to 0))
        assertThat(store.state.statusCharactersLeft).isEqualTo(0)
        store.accept(EditorStore.Intent.OnTextInput("$exact.", 0 to 0))
        assertThat(store.state.statusCharactersLeft).isEqualTo(-1)
    }

    @Test
    fun overLimitToolInsertionsLeaveDraftAndCaretIntact() = runTest {
        store.init()
        store.accept(EditorStore.Intent.FetchCachedInstanceInfo)
        val draft = "#te " + "x".repeat(store.state.statusCharactersLimit - 4)
        val selection = 3 to 3
        store.accept(EditorStore.Intent.OnTextInput(draft, selection))
        store.accept(EditorStore.Intent.OnEmojiSelected(Instances.emoji))
        assertThat(store.state.statusText).isEqualTo(draft)
        assertThat(store.state.statusTextSelection).isEqualTo(selection)
        store.accept(EditorStore.Intent.OnInputHintSelected(store.state.suggestions.single()))
        assertThat(store.state.statusText).isEqualTo(draft)
        assertThat(store.state.statusTextSelection).isEqualTo(selection)
        assertThat(store.state.statusCharactersLeft).isEqualTo(0)
    }

    @Test
    fun `OnEmojiSelected should update status text and selection`() = runTest {
        // given
        val emoji = Instances.emoji
        // when
        store.init()
        store.accept(EditorStore.Intent.FetchCachedInstanceInfo)
        store.accept(EditorStore.Intent.OnEmojiSelected(emoji))
        // then
        assertThat(store.state.statusText).isEqualTo(":${emoji.shortcode}:")
    }

    @Test
    fun `store creation should load cached config`() = runTest {
        // given
        // when
        store.init()
        store.accept(EditorStore.Intent.FetchCachedInstanceInfo)
        // then
        assertThat(store.state.instanceInfoLoaded).isTrue()
        assertThat(store.state.instanceInfo.domain).isNotEmpty()
        assertThat(store.state.instanceInfo.config.statuses.maxMediaAttachments).isNotEqualTo(0)
        assertThat(store.state.statusCharactersLeft).isGreaterThan(0)
        assertThat(labels.isNotEmpty())
        val label = labels.first()
        assertThat(label).hasClass(EditorStore.Label.InstanceConfigLoaded::class)
        label as EditorStore.Label.InstanceConfigLoaded
        assertThat(label.config).isEqualTo(Instances.instanceConfig)
    }

    @Test
    fun staleOrRepeatedApplyCannotReplaceOrResetLaterChoice() = runTest {
        store.init()
        store.accept(EditorStore.Intent.OpenSchedule)
        val first = checkNotNull(store.state.scheduleRequest)
        val local = LocalDateTime.parse("2026-01-01T09:00")
        store.accept(EditorStore.Intent.ApplySchedule(first, local))
        val original = checkNotNull(store.state.schedule)
        store.accept(EditorStore.Intent.OpenSchedule)
        val next = checkNotNull(store.state.scheduleRequest)
        store.accept(EditorStore.Intent.ApplySchedule(first, LocalDateTime.parse("2026-01-02T09:00")))
        store.accept(EditorStore.Intent.DismissSchedule(first))
        assertThat(store.state.scheduleRequest).isEqualTo(next)
        store.accept(EditorStore.Intent.ApplySchedule(next, LocalDateTime.parse("2026-01-03T09:00")))
        store.accept(EditorStore.Intent.ResetSchedule(original))
        assertThat(store.state.schedule?.instant).isEqualTo(Instant.parse("2026-01-03T09:00:00Z"))
        verifySuspend(exactly(0)) { api.sendStatusScheduled(any()) }
    }

    @Test
    fun gapFoldPastAndExpiredMinuteNeverCommit() = runTest {
        store.init()
        zone = TimeZone.of("America/New_York")
        nowProviderStub = Instant.parse("2026-01-01T12:00:00.001Z")
        store.accept(EditorStore.Intent.OpenSchedule)
        val request = checkNotNull(store.state.scheduleRequest)
        for (value in listOf("2026-03-08T02:30", "2026-11-01T01:30", "2025-12-31T23:00", "2026-01-01T07:05")) {
            store.accept(EditorStore.Intent.ApplySchedule(request, LocalDateTime.parse(value)))
            assertThat(store.state.schedule).isEqualTo(null)
            assertThat(store.state.scheduleRequest).isEqualTo(request)
        }
        active = false
        store.accept(EditorStore.Intent.ApplySchedule(request, LocalDateTime.parse("2026-01-01T07:06")))
        assertThat(store.state.schedule).isEqualTo(null)
    }

    @Test
    fun sendRechecksLeadTimeAndPreservesTheFailedDraft() = runTest {
        store.init()
        store.accept(EditorStore.Intent.FetchCachedInstanceInfo)
        store.accept(EditorStore.Intent.OnTextInput("Draft", 2 to 4))
        nowProviderStub = Instant.parse("2026-01-01T23:55:00Z")
        store.accept(EditorStore.Intent.OpenSchedule)
        val request = checkNotNull(store.state.scheduleRequest)
        store.accept(EditorStore.Intent.ApplySchedule(request, LocalDateTime.parse("2026-01-02T00:00")))
        val instant = Instant.parse("2026-01-02T00:00:00Z")
        assertThat(store.state.schedule?.instant).isEqualTo(instant)
        nowProviderStub = Instant.parse("2026-01-01T23:55:00.001Z")
        val draft = NewStatusBundle.Builder().status("Draft").scheduledAt(instant).build()
        store.accept(EditorStore.Intent.SendStatus(draft))
        assertThat(labels.count { it is EditorStore.Label.ErrorCaught }).isEqualTo(1)
        assertThat(store.state.schedule?.instant).isEqualTo(instant)
        assertThat(store.state.statusTextSelection).isEqualTo(2 to 4)
        assertThat(store.state.sendingActive).isFalse()
        verifySuspend(exactly(0)) { api.sendStatusScheduled(any()) }
        verifySuspend(exactly(0)) { api.sendStatus(any()) }
    }

    @Test
    fun `SendStatus should publish label on success`() = runTest {
        // given
        val bundle = NewStatusBundle.Builder().status("Test").build()
        // when
        store.init()
        store.accept(EditorStore.Intent.FetchCachedInstanceInfo)
        store.accept(EditorStore.Intent.SendStatus(bundle))
        // then
        assertThat(labels.count { it is EditorStore.Label.StatusSent }).isEqualTo(1)
        assertThat(store.state.sendingActive).isTrue()
    }

    @Test
    fun `SendStatus for scheduled status should publish label on success`() = runTest {
        // given
        val now: LocalDateTime = LocalDateTime.parse("2024-08-12T12:34:56.120")
        nowProviderStub = now.toInstant(TimeZone.UTC)

        zone = TimeZone.of("Asia/Kathmandu")
        val bundle = NewStatusBundle.Builder().status("Test").scheduledAt(Instant.parse("2026-12-31T18:25:00Z")).build()
        store.init()
        store.accept(EditorStore.Intent.FetchCachedInstanceInfo)
        store.accept(EditorStore.Intent.OpenSchedule)
        val request = checkNotNull(store.state.scheduleRequest)
        zone = TimeZone.of("America/New_York")
        store.accept(EditorStore.Intent.ApplySchedule(request, LocalDateTime.parse("2027-01-01T00:10")))
        assertThat(store.state.schedule?.instant).isEqualTo(bundle.scheduledAt)
        active = false
        store.accept(EditorStore.Intent.SendStatus(bundle))
        verifySuspend(exactly(0)) { api.sendStatusScheduled(any()) }
        active = true
        repeat(2) { store.accept(EditorStore.Intent.SendStatus(bundle)) }
        verifySuspend(exactly(1)) { api.sendStatusScheduled(bundle) }
        // then
        assertThat(labels.count { it is EditorStore.Label.ScheduledStatusSent }).isEqualTo(1)
        assertThat(store.state.sendingActive).isTrue()
    }

    @Test
    fun `SendStatus should throw an error on failure`() = runTest {
        // given
        val bundle = NewStatusBundle.Builder().status("Test").build()
        // when
        store.init()
        store.accept(EditorStore.Intent.FetchCachedInstanceInfo)
        everySuspend { api.sendStatus(any()) } throws IllegalStateException("Test")
        store.accept(EditorStore.Intent.SendStatus(bundle))
        // then
        assertThat(labels.count { it is EditorStore.Label.ErrorCaught }).isEqualTo(1)
        assertThat(store.state.sendingActive).isFalse()
    }

    @Test
    fun lostPostResponsePreservesDraftAndRetriesWithOriginalKey() = runTest {
        store.init()
        store.accept(EditorStore.Intent.FetchCachedInstanceInfo)
        store.accept(EditorStore.Intent.OnTextInput("Draft", 5 to 5))
        val draft = NewStatusBundle.Builder().status("Draft").build()
        everySuspend { api.sendStatus(any()) } throws TackleException.NetworkException(IllegalStateException("Timeout"))
        store.accept(EditorStore.Intent.SendStatus(draft))

        val error = labels.filterIsInstance<EditorStore.Label.ErrorCaught>().single().throwable
        assertThat(error).hasClass(TackleException.PostSubmissionUnconfirmed::class)
        assertThat(store.state.statusText).isEqualTo("Draft")
        assertThat(store.state.sendingActive).isFalse()
        assertThat(store.state.pendingSubmission?.idempotencyKey).isEqualTo(draft.idempotencyKey)

        everySuspend { api.sendStatus(any()) } returns Responses.statusNormal
        store.accept(EditorStore.Intent.SendStatus(draft.copy()))
        verifySuspend(exactly(2)) { api.sendStatus(matching { it.idempotencyKey == draft.idempotencyKey }) }
        assertThat(labels.count { it is EditorStore.Label.StatusSent }).isEqualTo(1)
        assertThat(store.state.pendingSubmission).isEqualTo(null)
    }

    @Test
    fun lostScheduledResponsePreservesScheduleAndRetriesWithOriginalKey() = runTest {
        store.init()
        store.accept(EditorStore.Intent.FetchCachedInstanceInfo)
        store.accept(EditorStore.Intent.OpenSchedule)
        val request = checkNotNull(store.state.scheduleRequest)
        store.accept(EditorStore.Intent.ApplySchedule(request, LocalDateTime.parse("2026-01-02T00:00")))
        val instant = Instant.parse("2026-01-02T00:00:00Z")
        val draft = NewStatusBundle.Builder().status("Draft").scheduledAt(instant).build()
        val timeout = TackleException.NetworkException(IllegalStateException("Timeout"))
        everySuspend { api.sendStatusScheduled(any()) } throws timeout
        store.accept(EditorStore.Intent.SendStatus(draft))

        val error = labels.filterIsInstance<EditorStore.Label.ErrorCaught>().single().throwable
        assertThat(error).hasClass(TackleException.PostSubmissionUnconfirmed::class)
        assertThat(store.state.schedule?.instant).isEqualTo(instant)
        assertThat(store.state.sendingActive).isFalse()
        assertThat(store.state.pendingSubmission?.idempotencyKey).isEqualTo(draft.idempotencyKey)

        everySuspend { api.sendStatusScheduled(any()) } returns Responses.statusScheduled
        store.accept(EditorStore.Intent.SendStatus(draft.copy()))
        verifySuspend(exactly(2)) { api.sendStatusScheduled(matching { it.idempotencyKey == draft.idempotencyKey }) }
        assertThat(labels.count { it is EditorStore.Label.ScheduledStatusSent }).isEqualTo(1)
        assertThat(store.state.pendingSubmission).isEqualTo(null)
    }

    @Test
    fun explicitRateLimitIsNotAnUnconfirmedSubmission() = runTest {
        store.init()
        store.accept(EditorStore.Intent.FetchCachedInstanceInfo)
        val limited = TackleException.RemoteServerException(null, 429, "Limited", retryAfter = "30")
        everySuspend { api.sendStatus(any()) } throws limited
        store.accept(EditorStore.Intent.SendStatus(NewStatusBundle.Builder().status("Draft").build()))
        assertThat(labels.filterIsInstance<EditorStore.Label.ErrorCaught>().single().throwable).isEqualTo(limited)
    }

    @Test
    fun retryReusesTheFailedSubmissionUntilThePayloadChanges() = runTest {
        store.init()
        store.accept(EditorStore.Intent.FetchCachedInstanceInfo)
        everySuspend { api.sendStatus(any()) } throws IllegalStateException("Lost response")
        val first = NewStatusBundle.Builder().status("Hello").build()
        store.accept(EditorStore.Intent.SendStatus(first))
        val retry = NewStatusBundle.Builder().status("Hello").build()
        store.accept(EditorStore.Intent.SendStatus(retry))
        assertThat(store.state.pendingSubmission?.idempotencyKey).isEqualTo(first.idempotencyKey)
        val changed = retry.copy(spoilerText = "New warning")
        store.accept(EditorStore.Intent.SendStatus(changed))
        assertThat(store.state.pendingSubmission?.idempotencyKey).isEqualTo(changed.idempotencyKey)
        assertThat(first.idempotencyKey == changed.idempotencyKey).isFalse()
    }

    @Test
    fun repeatedSendAfterSuccessDoesNotSubmitAnotherPost() = runTest {
        val bundle = NewStatusBundle.Builder().status("Reply").inReplyToId("042").build()
        store.init()
        store.accept(EditorStore.Intent.FetchCachedInstanceInfo)
        repeat(2) { store.accept(EditorStore.Intent.SendStatus(bundle)) }
        assertThat(labels.count { it is EditorStore.Label.StatusSent }).isEqualTo(1)
    }

    @Test
    fun sameQueryAtDifferentOffsetsInvalidatesCapturedRowAndDismissalCancelsPendingWork() = runTest {
        store.init()
        val draft = "@ab and @ab"
        store.accept(EditorStore.Intent.OnTextInput(draft, 3 to 3))
        val old = store.state.suggestions.single()
        store.accept(EditorStore.Intent.OnTextInput(draft, draft.length to draft.length))
        store.accept(EditorStore.Intent.OnInputHintSelected(old))
        assertThat(store.state.statusText).isEqualTo(draft)
        val active = store.state.suggestions.single()
        store.accept(EditorStore.Intent.OnInputHintSelected(active))
        assertThat(store.state.statusText).isEqualTo("@ab and @abby")
        assertThat(store.state.statusCharactersLeft).isEqualTo(-1)
        assertThat(store.state.suggestions).isEmpty()

        val gate = CompletableDeferred<Unit>()
        everySuspend { database.findEmojis(any()) } returns flow {
            gate.await()
            emit(Instances.customEmojiList)
        }
        store.accept(EditorStore.Intent.OnTextInput(":ab", 3 to 3))
        store.accept(EditorStore.Intent.DismissHints)
        gate.complete(Unit)
        assertThat(store.state.suggestions).isEmpty()
        assertThat(store.state.currentSuggestionRequest).isEqualTo(EditorInputHintRequest.None)
    }

    @Test
    fun emptyFailedAndSupersededSearchesCannotKeepOrRestoreOldResults() = runTest {
        store.init()
        store.accept(EditorStore.Intent.OnTextInput("@ab", 3 to 3))
        val old = store.state.suggestions.single()
        val gate = CompletableDeferred<Unit>()
        everySuspend { database.findEmojis(any()) } returns flow {
            gate.await()
            emit(Instances.customEmojiList)
        }
        store.accept(EditorStore.Intent.OnTextInput(":ab", 3 to 3))
        assertThat(store.state.suggestions).isEmpty()
        store.accept(EditorStore.Intent.OnTextInput("#ab", 3 to 3))
        gate.complete(Unit)
        assertThat(store.state.suggestions.single()).isEqualTo(com.sedsoftware.tackle.editor.model.EditorInputHintItem.HashTag("abstract"))
        everySuspend { api.search(any()) } returns Responses.searchResponseDefault.copy(accounts = emptyList())
        store.accept(EditorStore.Intent.OnTextInput("@ab", 3 to 3))
        assertThat(store.state.suggestions).isEmpty()
        everySuspend { api.search(any()) } throws IllegalStateException("offline")
        store.accept(EditorStore.Intent.OnTextInput("@abc", 4 to 4))
        store.accept(EditorStore.Intent.OnInputHintSelected(old))
        assertThat(store.state.statusText).isEqualTo("@abc")
        assertThat(store.state.suggestions).isEmpty()
        assertThat(labels.count { it is EditorStore.Label.ErrorCaught }).isEqualTo(1)
    }

}

internal class EditorHintStoreTest : EditorStoreSession() {
    @Test
    fun `OnTextInput should call for account hint suggestions`() = runTest {
        // given
        val text1 = "Some text"
        val text2 = "Some text @"
        val text3 = "Some text @a"
        val text4 = "Some text @ab"
        val text5 = "Clear"

        // when
        store.init()
        store.accept(EditorStore.Intent.FetchCachedInstanceInfo)
        store.accept(EditorStore.Intent.OnTextInput(text1, text1.length to text1.length))
        // then
        assertThat(store.state.suggestions).isEmpty()

        // when
        store.accept(EditorStore.Intent.OnTextInput(text2, text2.length to text2.length))
        // then
        assertThat(store.state.suggestions).isEmpty()

        // when
        store.accept(EditorStore.Intent.OnTextInput(text3, text3.length to text3.length))
        // then
        assertThat(store.state.suggestions).isEmpty()

        // when
        store.accept(EditorStore.Intent.OnTextInput(text4, text4.length to text4.length))
        // then
        assertThat(store.state.suggestions).isNotEmpty()
        assertThat(store.state.currentSuggestionRequest).isEqualTo(EditorInputHintRequest.Accounts("@ab"))

        // when
        store.accept(EditorStore.Intent.OnTextInput(text5, text5.length to text5.length))
        // then
        assertThat(store.state.suggestions).isEmpty()
    }

    @Test
    fun `account suggestion loading error should show error message`() = runTest {
        // given
        val text = "Some text @ab"
        everySuspend { api.search(any()) } throws IllegalStateException("Test")
        // when
        store.init()
        store.accept(EditorStore.Intent.FetchCachedInstanceInfo)
        store.accept(EditorStore.Intent.OnTextInput(text, text.length to text.length))
        // then
        assertThat(labels.count { it is EditorStore.Label.ErrorCaught }).isEqualTo(1)
    }

    @Test
    fun `OnTextInput should call for emoji hint suggestions`() = runTest {
        // given
        val text1 = "Some text"
        val text2 = "Some text :"
        val text3 = "Some text :a"
        val text4 = "Some text :ab"
        val text5 = "Clear"
        // when
        store.init()
        store.accept(EditorStore.Intent.FetchCachedInstanceInfo)
        store.accept(EditorStore.Intent.OnTextInput(text1, text1.length to text1.length))
        // then
        assertThat(store.state.suggestions).isEmpty()

        // when
        store.accept(EditorStore.Intent.OnTextInput(text2, text2.length to text2.length))
        // then
        assertThat(store.state.suggestions).isEmpty()

        // when
        store.accept(EditorStore.Intent.OnTextInput(text3, text3.length to text3.length))
        // then
        assertThat(store.state.suggestions).isEmpty()

        // when
        store.accept(EditorStore.Intent.OnTextInput(text4, text4.length to text4.length))
        // then
        assertThat(store.state.suggestions).isNotEmpty()
        assertThat(store.state.currentSuggestionRequest).isEqualTo(EditorInputHintRequest.Emojis(":ab"))

        // when
        store.accept(EditorStore.Intent.OnTextInput(text5, text5.length to text5.length))
        // then
        assertThat(store.state.suggestions).isEmpty()
    }

    @Test
    fun `emoji suggestion loading error should show error message`() = runTest {
        // given
        val text = "Some text :ab"
        // when
        store.init()
        store.accept(EditorStore.Intent.FetchCachedInstanceInfo)
        // then
        assertThat(store.state.instanceInfo).isEqualTo(Instances.instanceInfo)
        // when
        everySuspend { database.findEmojis(any()) } throws IllegalStateException("Test")
        store.accept(EditorStore.Intent.OnTextInput(text, text.length to text.length))
        // then
        assertThat(labels.count { it is EditorStore.Label.ErrorCaught }).isEqualTo(1)
    }

    @Test
    fun `OnTextInput should call for hashtag hint suggestions`() = runTest {
        // given
        val text1 = "Some text"
        val text2 = "Some text #"
        val text3 = "Some text #a"
        val text4 = "Some text #ab"
        val text5 = "Clear"

        // when
        store.init()
        store.accept(EditorStore.Intent.FetchCachedInstanceInfo)
        store.accept(EditorStore.Intent.OnTextInput(text1, text1.length to text1.length))
        // then
        assertThat(store.state.suggestions).isEmpty()

        // when
        store.accept(EditorStore.Intent.OnTextInput(text2, text2.length to text2.length))
        // then
        assertThat(store.state.suggestions).isEmpty()

        // when
        store.accept(EditorStore.Intent.OnTextInput(text3, text3.length to text3.length))
        // then
        assertThat(store.state.suggestions).isEmpty()

        // when
        store.accept(EditorStore.Intent.OnTextInput(text4, text4.length to text4.length))
        // then
        assertThat(store.state.suggestions).isNotEmpty()
        assertThat(store.state.currentSuggestionRequest).isEqualTo(EditorInputHintRequest.HashTags("#ab"))

        // when
        store.accept(EditorStore.Intent.OnTextInput(text5, text5.length to text5.length))
        // then
        assertThat(store.state.suggestions).isEmpty()
    }

    @Test
    fun `hashTag suggestion loading error should show error message`() = runTest {
        // given
        val text = "Some text #ab"
        everySuspend { api.search(any()) } throws IllegalStateException("Test")
        // when
        store.init()
        store.accept(EditorStore.Intent.FetchCachedInstanceInfo)
        store.accept(EditorStore.Intent.OnTextInput(text, text.length to text.length))
        // then
        assertThat(labels.count { it is EditorStore.Label.ErrorCaught }).isEqualTo(1)
    }

    @Test
    fun directHintNeverTruncatesRemoteRecipientAtServerLimit() = runTest {
        store.init()
        store.accept(EditorStore.Intent.FetchCachedInstanceInfo)
        val prefix = "a".repeat(store.state.statusCharactersLimit - 6) + " "
        val draft = prefix + "@jo@ex"
        store.accept(EditorStore.Intent.OnTextInput(draft, draft.length to draft.length))
        assertThat(store.state.currentSuggestionRequest).isEqualTo(EditorInputHintRequest.Accounts("@jo@ex"))
        store.accept(EditorStore.Intent.OnInputHintSelected(store.state.suggestions.single()))
        val expected = prefix + "@jo@example.org"
        assertThat(store.state.statusText).isEqualTo(expected)
        assertThat(store.state.statusTextSelection).isEqualTo(expected.length to expected.length)
        assertThat(store.state.statusCharactersLeft).isEqualTo(store.state.statusCharactersLimit - (prefix + "@jo").length)
    }

    @Test
    fun `OnInputHintSelected should insert input hint`() = runTest {
        // given
        val text = "Some text @tes"
        val expectedText = "Some text @testtest"
        val selection = text.length to text.length
        // when
        store.init()
        store.accept(EditorStore.Intent.FetchCachedInstanceInfo)
        store.accept(EditorStore.Intent.OnTextInput(text, selection))
        // then
        assertThat(store.state.currentSuggestionRequest).isEqualTo(EditorInputHintRequest.Accounts("@tes"))
        // and when
        store.accept(EditorStore.Intent.OnInputHintSelected(store.state.suggestions.single()))
        // then
        assertThat(store.state.statusText).isEqualTo(expectedText)
        assertThat(store.state.statusTextSelection).isEqualTo(expectedText.length to expectedText.length)
    }
}

package com.sedsoftware.tackle.editor.domain

import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.Flow
import com.sedsoftware.tackle.domain.TackleException
import com.sedsoftware.tackle.domain.model.CustomEmoji
import com.sedsoftware.tackle.domain.model.Instance
import com.sedsoftware.tackle.domain.model.NewStatusBundle
import com.sedsoftware.tackle.domain.model.ScheduledStatus
import com.sedsoftware.tackle.domain.model.Search
import com.sedsoftware.tackle.domain.model.SearchRequestBundle
import com.sedsoftware.tackle.domain.model.Status
import com.sedsoftware.tackle.editor.EditorComponentGateways
import com.sedsoftware.tackle.editor.extension.hasScheduledDate
import com.sedsoftware.tackle.editor.extension.hintRange
import com.sedsoftware.tackle.editor.model.EditorInputHintItem
import com.sedsoftware.tackle.editor.model.EditorInputHintRequest
import com.sedsoftware.tackle.editor.model.toEditorInputHintAccount
import com.sedsoftware.tackle.editor.model.toEditorInputHintEmoji
import com.sedsoftware.tackle.editor.model.toEditorInputHintHashTag
import com.sedsoftware.tackle.utils.ScheduledTime
import kotlinx.coroutines.flow.first
import kotlinx.datetime.Clock.System
import kotlinx.datetime.Instant
import kotlinx.datetime.TimeZone

internal class EditorManager(
    private val api: EditorComponentGateways.Api,
    private val database: EditorComponentGateways.Database,
    private val tools: EditorComponentGateways.Tools,
    private val nowInstantProvider: () -> Instant = { System.now() },
    private val timeZoneProvider: () -> TimeZone = { TimeZone.currentSystemDefault() },
) {

    fun getCachedInstanceInfo(): Flow<Instance> = flow {
        emitAll(database.getCachedInstanceInfo())
    }

    suspend fun searchForAccounts(query: String): Result<List<EditorInputHintItem>> = runCatching {
        val response: Search = api.search(
            SearchRequestBundle(
                query = query,
                type = SEARCH_TYPE_ACCOUNT,
                resolve = false,
                limit = SEARCH_LIMIT,
            )
        )

        response.accounts.map { it.toEditorInputHintAccount() }
    }

    suspend fun searchForEmojis(query: String): Result<List<EditorInputHintItem>> = runCatching {
        val response: List<CustomEmoji> = database.findEmojis(query).first()
        response.take(SEARCH_LIMIT).map { it.toEditorInputHintEmoji() }
    }

    suspend fun searchForHashTags(query: String): Result<List<EditorInputHintItem>> = runCatching {
        val response: Search = api.search(
            SearchRequestBundle(
                query = query,
                type = SEARCH_TYPE_HASHTAG,
                excludeUnreviewed = true,
                limit = SEARCH_LIMIT,
            )
        )

        response.hashtags.map { it.toEditorInputHintHashTag() }
    }

    suspend fun sendStatus(bundle: NewStatusBundle): Result<Status> = runCatching {
        val response = api.sendStatus(bundle)
        return@runCatching response
    }

    suspend fun sendScheduledStatus(bundle: NewStatusBundle): Result<ScheduledStatus> = runCatching {
        if (bundle.hasScheduledDate) {
            ScheduledTime.resolve(
                dateMillis = bundle.scheduledAtDate,
                hour = bundle.scheduledAtHour,
                minute = bundle.scheduledAtMinute,
                now = nowInstantProvider(),
                timeZone = timeZoneProvider(),
            ) ?: throw TackleException.ScheduleDateTooShort
        }

        val response = api.sendStatusScheduled(bundle)
        return@runCatching response
    }

    fun checkForInputHint(inputText: String, inputPosition: Pair<Int, Int>): EditorInputHintRequest {
        val range = inputText.hintRange(inputPosition.second) ?: return EditorInputHintRequest.None
        val sequence = inputText.substring(range)
        val marker = sequence.first()
        val sequenceLongEnough = sequence.length >= MINIMAL_INPUT_HELP_LENGTH

        return when {
            sequenceLongEnough && marker == ACCOUNT_MARKER -> EditorInputHintRequest.Accounts(sequence)
            sequenceLongEnough && marker == EMOJI_MARKER -> EditorInputHintRequest.Emojis(sequence)
            sequenceLongEnough && marker == HASHTAG_MARKER -> EditorInputHintRequest.HashTags(sequence)
            else -> EditorInputHintRequest.None
        }
    }

    fun getInputHintDelay(): Long = tools.getInputHintDelay()

    private companion object {
        const val SEARCH_TYPE_ACCOUNT = "accounts"
        const val SEARCH_TYPE_HASHTAG = "hashtags"
        const val SEARCH_LIMIT = 10
        const val ACCOUNT_MARKER = '@'
        const val EMOJI_MARKER = ':'
        const val HASHTAG_MARKER = '#'
        const val MINIMAL_INPUT_HELP_LENGTH = 3
    }
}

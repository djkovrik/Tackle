package com.sedsoftware.tackle.editor.domain

import kotlinx.datetime.LocalDateTime
import com.sedsoftware.tackle.editor.ScheduleRequest
import com.sedsoftware.tackle.editor.PostSchedule
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.Flow
import com.sedsoftware.tackle.domain.TackleException
import com.sedsoftware.tackle.domain.model.Instance
import com.sedsoftware.tackle.domain.model.NewStatusBundle
import com.sedsoftware.tackle.domain.model.ScheduledStatus
import com.sedsoftware.tackle.domain.model.Search
import com.sedsoftware.tackle.domain.model.SearchRequestBundle
import com.sedsoftware.tackle.domain.model.Status
import com.sedsoftware.tackle.editor.EditorComponentGateways
import com.sedsoftware.tackle.editor.extension.hintRange
import com.sedsoftware.tackle.editor.model.EditorInputHintItem
import com.sedsoftware.tackle.editor.model.EditorInputHintRequest
import com.sedsoftware.tackle.editor.model.toEditorInputHintAccount
import com.sedsoftware.tackle.editor.model.toEditorInputHintEmoji
import com.sedsoftware.tackle.editor.model.toEditorInputHintHashTag
import com.sedsoftware.tackle.utils.ScheduledTime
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

    fun observeHints(request: EditorInputHintRequest): Flow<List<EditorInputHintItem>> = flow {
        when (request) {
            is EditorInputHintRequest.Accounts -> emit(searchForAccounts(request.query.drop(1)).getOrThrow())
            is EditorInputHintRequest.HashTags -> emit(searchForHashTags(request.query.drop(1)).getOrThrow())
            is EditorInputHintRequest.Emojis -> database.findEmojis(request.query.drop(1)).collect { emojis ->
                emit(emojis.take(SEARCH_LIMIT).map { it.toEditorInputHintEmoji() })
            }
            EditorInputHintRequest.None -> Unit
        }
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

    fun openSchedule(): ScheduleRequest = ScheduleRequest(nowInstantProvider(), timeZoneProvider())

    fun applySchedule(request: ScheduleRequest, local: LocalDateTime): PostSchedule? =
        ScheduledTime.resolve(local, nowInstantProvider(), request.zone)?.let { PostSchedule(it, request.zone) }

    suspend fun sendScheduledStatus(bundle: NewStatusBundle): Result<ScheduledStatus> = runCatching {
        val instant = requireNotNull(bundle.scheduledAt)
        if (instant < ScheduledTime.earliest(nowInstantProvider())) throw TackleException.ScheduleDateTooShort
        api.sendStatusScheduled(bundle)
    }

    fun checkForInputHint(inputText: String, inputPosition: Pair<Int, Int>): EditorInputHintRequest {
        if (inputPosition.first != inputPosition.second) return EditorInputHintRequest.None
        val range = inputText.hintRange(inputPosition.second) ?: return EditorInputHintRequest.None
        val sequence = inputText.substring(range.first, inputPosition.second)
        val marker = sequence.first()

        return when {
            marker == ACCOUNT_MARKER -> EditorInputHintRequest.Accounts(sequence)
            marker == EMOJI_MARKER -> EditorInputHintRequest.Emojis(sequence)
            marker == HASHTAG_MARKER -> EditorInputHintRequest.HashTags(sequence)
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
    }
}

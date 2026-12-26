package com.sedsoftware.tackle.editor.emojis.domain

import com.sedsoftware.tackle.domain.model.CustomEmoji
import com.sedsoftware.tackle.editor.emojis.EditorEmojisGateways
import com.sedsoftware.tackle.utils.extension.toLocalDateCustom
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.datetime.Clock
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

internal class EditorEmojisManager(
    private val api: EditorEmojisGateways.Api,
    private val database: EditorEmojisGateways.Database,
    private val settings: EditorEmojisGateways.Settings,
    private val today: LocalDate = today(),
) {

    fun isCurrentSession(): Boolean = settings.isCurrentSession()

    suspend fun fetchServerEmojis(): Result<Unit> = runCatching {
        if (!isCurrentSession()) return@runCatching
        val lastSyncDate: LocalDate = settings.emojiLastCachedTimestamp.toLocalDateCustom()

        if (isDateNotToday(lastSyncDate)) {
            val response: List<CustomEmoji> = api.getServerEmojis()
            currentCoroutineContext().ensureActive()
            if (!isCurrentSession()) return@runCatching
            database.insertEmojis(response)
            if (isCurrentSession()) settings.emojiLastCachedTimestamp = today.toString()
        }
    }

    fun observeCachedEmojis(): Flow<Map<String, List<CustomEmoji>>> = flow {
        if (isCurrentSession()) emitAll(database.observeEmojis())
    }

    private fun isDateNotToday(first: LocalDate): Boolean =
        first.year != today.year || first.dayOfYear != today.dayOfYear

    private companion object {
        fun today(): LocalDate = Clock.System.now().toLocalDateTime(timeZone = TimeZone.currentSystemDefault()).date
    }
}

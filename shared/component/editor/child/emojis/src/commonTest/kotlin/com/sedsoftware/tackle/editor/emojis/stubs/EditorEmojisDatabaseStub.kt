package com.sedsoftware.tackle.editor.emojis.stubs

import com.sedsoftware.tackle.domain.model.CustomEmoji
import com.sedsoftware.tackle.editor.emojis.EditorEmojisGateways
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

class EditorEmojisDatabaseStub : EditorEmojisGateways.Database {

    private val cache = MutableStateFlow<List<CustomEmoji>>(emptyList())
    var observationError = false

    var cachedEmoji: List<CustomEmoji>
        get() = cache.value
        set(value) {
            cache.value = value
        }

    override suspend fun insertEmojis(list: List<CustomEmoji>) {
        cachedEmoji = list
    }

    override suspend fun observeEmojis(): Flow<Map<String, List<CustomEmoji>>> {
        check(!observationError)
        return cache.map { list -> list.groupBy { it.category } }
    }
}

package com.sedsoftware.tackle.network.mapper

import com.sedsoftware.tackle.domain.model.MastodonList
import com.sedsoftware.tackle.domain.model.type.ListRepliesPolicy
import com.sedsoftware.tackle.network.response.MastodonListResponse

internal object MastodonListMapper {
    fun map(from: MastodonListResponse): MastodonList =
        MastodonList(
            id = from.id,
            title = from.title,
            repliesPolicy = ListRepliesPolicy.entries.firstOrNull { it.name.lowercase() == from.repliesPolicy },
            exclusive = from.exclusive,
        )
}

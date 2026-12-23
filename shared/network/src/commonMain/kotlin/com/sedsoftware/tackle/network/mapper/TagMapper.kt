package com.sedsoftware.tackle.network.mapper

import com.sedsoftware.tackle.domain.model.HashTag
import com.sedsoftware.tackle.domain.model.HashTagHistory
import com.sedsoftware.tackle.network.response.HashTagResponse

internal object TagMapper {

    fun map(from: HashTagResponse): HashTag =
        HashTag(
            name = from.name,
            url = from.url,
            history = from.history.orEmpty().map {
                HashTagHistory(it?.day.orEmpty(), it?.uses.orEmpty(), it?.accounts.orEmpty())
            },
            following = from.following,
            trendable = from.trendable,
            usable = from.usable,
            requiresReview = from.requiresReview,
        )
}

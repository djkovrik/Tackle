package com.sedsoftware.tackle.network.mapper

import com.sedsoftware.tackle.domain.model.Announcement
import com.sedsoftware.tackle.domain.model.AnnouncementReaction
import com.sedsoftware.tackle.network.response.AnnouncementResponse

internal object AnnouncementMapper {
    fun map(from: AnnouncementResponse): Announcement =
        Announcement(
            id = from.id,
            content = from.content,
            read = from.read,
            reactions = from.reactions.map { AnnouncementReaction(it.name, it.count, it.me) },
            reactionsAllowed = from.reactionsAllowed,
        )
}

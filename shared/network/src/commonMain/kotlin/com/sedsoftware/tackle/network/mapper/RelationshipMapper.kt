package com.sedsoftware.tackle.network.mapper

import com.sedsoftware.tackle.domain.model.FollowOptions
import com.sedsoftware.tackle.domain.model.Relationship
import com.sedsoftware.tackle.network.response.RelationshipResponse

internal object RelationshipMapper {
    fun map(from: RelationshipResponse): Relationship =
        Relationship(
            id = from.id,
            following = from.following,
            requested = from.requested,
            followedBy = from.followedBy,
            requestedBy = from.requestedBy,
            note = from.note.orEmpty(),
            noteProvided = from.note != null,
            options = FollowOptions(from.showingReblogs, from.notifying, from.languages.orEmpty()),
            blocking = from.blocking,
        )
}

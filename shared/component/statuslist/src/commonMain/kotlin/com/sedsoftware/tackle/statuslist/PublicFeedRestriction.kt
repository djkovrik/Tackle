package com.sedsoftware.tackle.statuslist

import com.sedsoftware.tackle.domain.model.PublicFeedAccess
import com.sedsoftware.tackle.domain.model.type.Timeline

data class PublicFeedRestriction(
    val server: String,
    val scope: Scope,
    val alternativeAvailable: Boolean = true,
) {
    enum class Scope { ALL, LOCAL, REMOTE }
}

// All is the server's union. A missing rule never proves either access or a restriction.
internal fun PublicFeedAccess.restriction(timeline: Timeline, server: String): PublicFeedRestriction? {
    if (timeline !is Timeline.Public) return null
    return when {
        local == false && remote == false -> PublicFeedRestriction(server, PublicFeedRestriction.Scope.ALL)
        timeline.local && local == false -> PublicFeedRestriction(server, PublicFeedRestriction.Scope.LOCAL, remote == true)
        timeline.remote && remote == false -> PublicFeedRestriction(server, PublicFeedRestriction.Scope.REMOTE, local == true)
        else -> null
    }
}

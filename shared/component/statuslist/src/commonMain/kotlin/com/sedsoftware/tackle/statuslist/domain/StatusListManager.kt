package com.sedsoftware.tackle.statuslist.domain

import com.sedsoftware.tackle.domain.model.StatusPage
import com.sedsoftware.tackle.domain.model.params.ParamsContent
import com.sedsoftware.tackle.domain.model.params.ParamsPagination
import com.sedsoftware.tackle.domain.model.type.Timeline
import com.sedsoftware.tackle.main.StatusComponentGateways

internal class StatusListManager(
    private val timeline: Timeline,
    private val api: StatusComponentGateways.Api,
) {

    suspend fun loadStatusList(pageSize: Int, maxId: String? = null): Result<StatusPage> =
        runCatching {
            val pagination = ParamsPagination(limit = pageSize, maxId = maxId)
            when (timeline) {
                is Timeline.Home -> api.homeTimeline(pagination)

                is Timeline.Account -> api.accountStatuses(timeline.id, timeline.section, pagination)

                is Timeline.Public -> api.publicTimeline(
                    pagination = pagination,
                    content = if (timeline.local) {
                        ParamsContent(
                            local = true,
                            onlyMedia = false,
                        )
                    } else {
                        ParamsContent(
                            remote = true,
                            onlyMedia = false,
                        )
                    },
                )

                is Timeline.HashTag -> api.hashTagTimeline(
                    hashTag = timeline.hashtag,
                    pagination = pagination,
                    content = null,
                )

                is Timeline.List -> api.listTimeline(
                    listId = timeline.listId,
                    pagination = pagination,
                )
            }
        }
}

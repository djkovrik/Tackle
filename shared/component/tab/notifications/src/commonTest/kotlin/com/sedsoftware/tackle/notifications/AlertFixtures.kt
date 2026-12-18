package com.sedsoftware.tackle.notifications

import com.sedsoftware.tackle.domain.model.Alert
import com.sedsoftware.tackle.domain.model.Filter
import com.sedsoftware.tackle.domain.model.FilterResult
import com.sedsoftware.tackle.domain.model.Status
import com.sedsoftware.tackle.domain.model.type.FilterAction
import com.sedsoftware.tackle.domain.model.type.FilterContext
import com.sedsoftware.tackle.domain.model.type.ShortDateUnit
import com.sedsoftware.tackle.domain.model.type.StatusVisibility

internal object AlertFixtures {
    fun filtered(action: FilterAction, context: FilterContext = FilterContext.NOTIFICATIONS): Status {
        val rule = Filter("1", "Sports", listOf(context), null, action, emptyList(), emptyList())
        return status.copy(filtered = listOf(FilterResult(rule, emptyList(), emptyList())))
    }

    val status: Status = Status(
        id = "309",
        uri = "uri",
        createdAt = Instances.account.createdAt,
        createdAtShort = ShortDateUnit.Now,
        createdAtPretty = "02.01.2023 23:40",
        editedAt = Instances.account.createdAt,
        editedAtShort = ShortDateUnit.Now,
        editedAtPretty = "02.01.2023 23:40",
        account = Instances.account,
        content = "Test content",
        contentAsPlainText = "Test content",
        visibility = StatusVisibility.PUBLIC,
        sensitive = false,
        spoilerText = "",
        mediaAttachments = emptyList(),
        application = null,
        mentions = emptyList(),
        tags = emptyList(),
        emojis = emptyList(),
        reblogsCount = 1,
        favouritesCount = 2,
        repliesCount = 3,
        url = "url",
        inReplyToId = "",
        inReplyToAccountId = "",
        reblog = null,
        poll = null,
        language = "en",
        text = "Text",
        favourited = false,
        reblogged = false,
        muted = false,
        bookmarked = false,
        pinned = false,
        filtered = emptyList(),
        card = null,
    )

    val recent = Alert("group:opaque", "18446744073709551616", "favourite", listOf(Instances.account), status, count = 2)
    val previous = Alert("previous", "99", "follow", listOf(Instances.account))
}

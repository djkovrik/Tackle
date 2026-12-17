package com.sedsoftware.tackle.search.integration

import com.sedsoftware.tackle.domain.model.Account
import com.sedsoftware.tackle.domain.model.HashTag
import com.sedsoftware.tackle.domain.model.Status
import com.sedsoftware.tackle.domain.model.type.ShortDateUnit
import com.sedsoftware.tackle.domain.model.type.StatusVisibility
import kotlinx.datetime.LocalDateTime

internal object SearchFixtures {
    private val date = LocalDateTime(2026, 1, 1, 12, 0)

    val account = Account(
        id = "local-id", username = "alex", acct = "alex@remote.example", displayName = "Alex",
        note = "", url = "https://remote.example/@alex", uri = "", avatar = "", avatarStatic = "",
        header = "", headerStatic = "", locked = false, fields = emptyList(), emojis = emptyList(),
        bot = false, group = false, discoverable = true, noIndex = false, moved = null,
        suspended = false, limited = false, createdAt = date, lastStatusAt = date.date,
        statusesCount = 1, followersCount = 0, followingCount = 0, source = null, role = null,
    )

    val post = Status(
        id = "local-post", uri = "", createdAt = date, createdAtShort = ShortDateUnit.Now,
        createdAtPretty = "", account = account, content = "Hello", contentAsPlainText = "Hello",
        visibility = StatusVisibility.PUBLIC, sensitive = false, spoilerText = "", mediaAttachments = emptyList(),
        application = null, mentions = emptyList(), tags = emptyList(), emojis = emptyList(),
        reblogsCount = 0, favouritesCount = 0, repliesCount = 0, url = "https://remote.example/@alex/42",
        inReplyToId = "", inReplyToAccountId = "", reblog = null, poll = null, card = null,
        language = "en", text = "", editedAt = null, editedAtShort = null, editedAtPretty = null,
        favourited = false, reblogged = false, muted = false, bookmarked = false, pinned = false, filtered = emptyList(),
    )

    fun tag(name: String) = HashTag(name, "https://local.example/tags/$name", emptyList(), false, true, true, false)
}

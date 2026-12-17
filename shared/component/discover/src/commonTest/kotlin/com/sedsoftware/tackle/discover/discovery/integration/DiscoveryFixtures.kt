package com.sedsoftware.tackle.discover.discovery.integration

import com.sedsoftware.tackle.domain.model.Account
import com.sedsoftware.tackle.domain.model.Status
import com.sedsoftware.tackle.domain.model.type.ShortDateUnit
import com.sedsoftware.tackle.domain.model.type.StatusVisibility.PUBLIC
import com.sedsoftware.tackle.utils.extension.toLocalDateCustom
import com.sedsoftware.tackle.utils.extension.toLocalDateTimeCustom
import kotlinx.datetime.LocalDateTime

internal object DiscoveryFixtures {
    private val account: Account = Account(
        id = "12345",
        username = "laura",
        acct = "laura@social.example.org",
        displayName = "laura",
        note = "123",
        url = "url",
        uri = "uri",
        avatar = "url",
        avatarStatic = "url",
        header = "url",
        headerStatic = "url",
        locked = false,
        fields = emptyList(),
        emojis = emptyList(),
        bot = false,
        group = false,
        discoverable = false,
        noIndex = false,
        suspended = false,
        limited = false,
        createdAt = "2023-01-02T23:40:57.12".toLocalDateTimeCustom(),
        lastStatusAt = "2023-01-02".toLocalDateCustom(),
        statusesCount = 123L,
        followersCount = 321L,
        followingCount = 1234L,
        moved = null,
        source = null,
        role = null,
    )

    val status: Status = Status(
        id = "id",
        uri = "uri",
        createdAt = LocalDateTime.parse("2023-01-02T23:40:57.120"),
        createdAtShort = ShortDateUnit.Now,
        createdAtPretty = "02.01.2023 23:40",
        editedAt = LocalDateTime.parse("2023-01-02T23:40:57.120"),
        editedAtShort = ShortDateUnit.Now,
        editedAtPretty = "02.01.2023 23:40",
        account = account,
        content = "Test content",
        contentAsPlainText = "Test content",
        visibility = PUBLIC,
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
}

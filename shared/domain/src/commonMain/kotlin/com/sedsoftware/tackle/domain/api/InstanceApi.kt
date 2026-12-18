package com.sedsoftware.tackle.domain.api

import com.sedsoftware.tackle.domain.model.Announcement
import com.sedsoftware.tackle.domain.model.Instance
import com.sedsoftware.tackle.domain.model.InstanceDocument

interface InstanceApi {
    /** [Current server and rules](https://docs.joinmastodon.org/methods/instance/#v2), Mastodon 4.0+. */
    suspend fun getServerInfo(): Instance

    /**
     * [Extended description](https://docs.joinmastodon.org/methods/instance/#extended_description) and
     * [privacy policy](https://docs.joinmastodon.org/methods/instance/#privacy_policy) since 4.0,
     * [terms of service](https://docs.joinmastodon.org/methods/instance/#terms_of_service) since 4.4.
     * Returns HTML, or null for an unpublished or unsupported document.
     */
    suspend fun getInstanceDocument(document: InstanceDocument): String?

    /** [Announcements](https://docs.joinmastodon.org/methods/announcements/#get), user token since 3.1. */
    suspend fun getAnnouncements(): List<Announcement>

    /** [Mark as read](https://docs.joinmastodon.org/methods/announcements/#dismiss), write:accounts. */
    suspend fun dismissAnnouncement(id: String)

    /** [Add a reaction](https://docs.joinmastodon.org/methods/announcements/#put-reactions), write:favourites. */
    suspend fun addAnnouncementReaction(id: String, name: String)

    /** [Remove a reaction](https://docs.joinmastodon.org/methods/announcements/#delete-reactions), write:favourites. */
    suspend fun removeAnnouncementReaction(id: String, name: String)
}

package com.sedsoftware.tackle.domain.api

import com.sedsoftware.tackle.domain.model.PrivacyRegion

/** [Shared region service](https://2.27.127.117:18443/v1/privacy/region), independent of the Mastodon session. */
fun interface PrivacyRegionApi {
    /** Returns null for a transport outage or HTTP 5xx. Rejected responses throw. */
    suspend fun fetch(): PrivacyRegion?
}

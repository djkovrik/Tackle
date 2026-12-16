package com.sedsoftware.tackle.auth.domain

import com.sedsoftware.tackle.utils.extension.trimUrl

internal data class ServerAddress(val domain: String, val inviteCode: String?) {
    val origin: String get() = "https://$domain"
    val display: String get() = if (inviteCode == null) domain else "$origin/invite/$inviteCode"

    companion object {
        private val server = Regex("""[\w-]+(?:\.[\w-]+)+(?::\d+)?""")
        private val invitation = Regex("""https://([^/]+)/invite/([a-zA-Z0-9_-]+)/?(?:[?#].*)?""")

        fun parse(input: String): ServerAddress? {
            val text = input.trim()
            val match = invitation.matchEntire(text)
            if (match == null && "/invite/" in text) return null
            val domain = match?.groupValues?.get(1) ?: text.trimUrl().trimEnd('/')
            if (!server.matches(domain)) return null
            return ServerAddress(domain, match?.groupValues?.get(2))
        }
    }
}

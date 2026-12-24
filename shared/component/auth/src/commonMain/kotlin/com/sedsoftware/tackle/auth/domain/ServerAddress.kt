package com.sedsoftware.tackle.auth.domain

internal data class ServerAddress(val domain: String, val inviteCode: String?) {
    val origin: String get() = "https://$domain"
    val display: String get() = if (inviteCode == null) domain else "$origin/invite/$inviteCode"

    companion object {
        private const val MAX_PORT = 65535
        private val server = Regex("""[\w-]+(?:\.[\w-]+)+(?::\d+)?""")
        private val invitation = Regex("""https://([^/]+)/invite/([a-zA-Z0-9_-]+)/?(?:[?#].*)?""")

        // Strip exactly one scheme. Handles are allowed only outside URLs.
        private fun authority(text: String): String = when {
            text.startsWith("https://", true) || text.startsWith("http://", true) ->
                text.substringAfter("://").removeSuffix("/")
            '@' in text && handle.matches(text.substringBeforeLast('@')) -> text.substringAfterLast('@')
            else -> text.removeSuffix("/")
        }

        fun parse(input: String): ServerAddress? {
            val text = input.trim()
            val match = invitation.matchEntire(text)
            if (match == null && "/invite/" in text) return null
            val domain = match?.groupValues?.get(1) ?: authority(text)
            val invalidPort = ':' in domain && domain.substringAfter(':').toIntOrNull() !in 1..MAX_PORT
            if (!server.matches(domain) || invalidPort) return null
            return ServerAddress(domain, match?.groupValues?.get(2))
        }
    }
}

// Project an entered address for display without repeating the invitation in labels or actions.
fun serverDisplayDomain(input: String): String? = ServerAddress.parse(input)?.domain

private val handle = Regex("""@?[\w.-]+""")

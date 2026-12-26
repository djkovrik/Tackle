package com.sedsoftware.tackle.domain.model

import com.sedsoftware.tackle.domain.model.params.ParamsList

/** [List settings](https://docs.joinmastodon.org/methods/lists/#create) available on this instance. */
class ListCapabilities private constructor(
    val lists: Boolean,
    val repliesPolicy: Boolean,
    val exclusive: Boolean,
) {
    /** Preserve any setting that the server did not expose on an existing list. */
    fun forWrite(params: ParamsList, existing: MastodonList? = null): ParamsList {
        require(lists)
        return params.copy(
            repliesPolicy = params.repliesPolicy.takeIf { repliesPolicy && (existing == null || existing.repliesPolicy != null) },
            exclusive = params.exclusive.takeIf { exclusive && (existing == null || existing.exclusive != null) },
        )
    }

    companion object {
        fun from(instance: Instance?): ListCapabilities {
            // Mastodon started advertising api_versions.mastodon in 4.3.
            if ((instance?.config?.mastodonApiVersion ?: 0) > 0) return ListCapabilities(true, true, true)
            val (major, minor) = instance?.mastodonVersionPrefix() ?: (0 to 0)
            fun supports(firstMajor: Int, firstMinor: Int): Boolean =
                major > firstMajor || (major == firstMajor && minor >= firstMinor)

            return ListCapabilities(
                lists = supports(firstMajor = 2, firstMinor = 1),
                repliesPolicy = supports(firstMajor = 3, firstMinor = 3),
                exclusive = supports(firstMajor = 4, firstMinor = 2),
            )
        }
    }
}

private val versionPrefix = Regex("""^(\d+)\.(\d+)(?:[.\-+]|$)""")

fun Instance.mastodonVersionPrefix(): Pair<Int, Int>? {
    val parts = versionPrefix.find(version)?.groupValues
    val major = parts?.get(1)?.toIntOrNull()
    val minor = parts?.get(2)?.toIntOrNull()
    return if (major != null && minor != null) major to minor else null
}

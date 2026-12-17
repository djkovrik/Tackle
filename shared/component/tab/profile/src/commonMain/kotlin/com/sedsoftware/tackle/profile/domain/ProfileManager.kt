package com.sedsoftware.tackle.profile.domain

import com.sedsoftware.tackle.profile.ProfileApi
import kotlinx.coroutines.CancellationException

internal class ProfileManager(private val api: ProfileApi) {
    suspend fun approval(change: Boolean?): Result<Boolean> = runCatching {
        if (change == null) api.loadApproval() else api.saveApproval(change)
    }.onFailure { if (it is CancellationException) throw it }
}

package com.sedsoftware.tackle.settings.internal

/** Persist a checkpoint before the next irreversible step and flush erasure before unlocking login. */
internal interface DeletionSettings {
    fun checkpoint(key: String, step: Int)
    fun erase(keys: Set<String>, revisionKey: String, revision: Long)
}

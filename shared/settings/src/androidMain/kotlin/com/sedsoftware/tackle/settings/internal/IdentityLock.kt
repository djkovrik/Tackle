package com.sedsoftware.tackle.settings.internal

private val identityLock = Any()

internal actual fun <T> withIdentityLock(action: () -> T): T = synchronized(identityLock, action)

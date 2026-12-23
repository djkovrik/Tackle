package com.sedsoftware.tackle.settings.internal

internal expect fun <T> withIdentityLock(action: () -> T): T

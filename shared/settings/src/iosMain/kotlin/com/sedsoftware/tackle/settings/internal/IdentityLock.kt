package com.sedsoftware.tackle.settings.internal

import platform.Foundation.NSRecursiveLock

private val identityLock = NSRecursiveLock()

internal actual fun <T> withIdentityLock(action: () -> T): T {
    identityLock.lock()
    return try {
        action()
    } finally {
        identityLock.unlock()
    }
}

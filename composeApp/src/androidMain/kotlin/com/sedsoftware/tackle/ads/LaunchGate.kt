package com.sedsoftware.tackle.ads

internal class LaunchGate {
    private var used = false
    private var open = false

    fun start(coldLauncher: Boolean, previousStarts: Int, signedIn: Boolean, lastShown: Long, now: Long): Boolean {
        if (used) return false
        used = true
        open = coldLauncher && previousStarts >= 3 && signedIn && (lastShown == 0L || now - lastShown >= 86_400_000L)
        return open
    }

    fun canShow(neutral: Boolean, resumed: Boolean): Boolean = open && neutral && resumed

    fun close() {
        used = true
        open = false
    }
}

internal enum class Decision { ASK, BLOCK, LOAD, LOAD_WITH_CONSENT }

internal fun decide(required: Boolean?, policy: String?, choicePolicy: String?, accepted: Boolean?): Decision = when {
    required == null && accepted == false -> Decision.BLOCK
    required != true -> Decision.LOAD
    choicePolicy != policy || accepted == null -> Decision.ASK
    accepted -> Decision.LOAD_WITH_CONSENT
    else -> Decision.BLOCK
}

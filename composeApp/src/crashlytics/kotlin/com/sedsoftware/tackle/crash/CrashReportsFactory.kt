package com.sedsoftware.tackle.crash

import com.google.firebase.crashlytics.FirebaseCrashlytics

internal fun createCrashReports(): CrashReports? = try {
    FirebaseReports(FirebaseCrashlytics.getInstance())
} catch (_: IllegalStateException) {
    // FirebaseInitProvider did not initialize the default app.
    null
}

private class FirebaseReports(private val sdk: FirebaseCrashlytics) : CrashReports {
    override fun check(onResult: (Boolean) -> Unit) {
        sdk.checkForUnsentReports().addOnCompleteListener { task ->
            onResult(task.isSuccessful && task.result == true)
        }
    }

    override fun send() = sdk.sendUnsentReports()

    override fun delete() = sdk.deleteUnsentReports()
}

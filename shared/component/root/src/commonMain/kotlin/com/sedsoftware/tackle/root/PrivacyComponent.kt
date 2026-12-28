package com.sedsoftware.tackle.root

import com.arkivanov.decompose.value.Value

interface PrivacyComponent {
    val preferences: com.sedsoftware.tackle.profile.preferences.PreferencesComponent? get() = null
    val model: Value<Model>
    fun onAction(action: Action)

    data class Model(
        val server: String = "",
        val stage: Stage = Stage.IDLE,
        val cacheBytes: Long? = null,
        val android: Boolean = false,
    )

    enum class Stage {
        IDLE, CONFIRM_DEVICE, DELETING,
        PARTIAL, LOCAL_FAILED, CONFIRM_ACCOUNT, MAIL_FAILED, LINK_FAILED,
    }

    enum class Action {
        DEVICE, ACCOUNT, CANCEL, CONFIRM, RETRY, LOCAL_ONLY, ACCOUNT_SETTINGS, POLICY, DELETION, CHILD_SAFETY, REPORT, CONTACT,
    }
}

object PrivacyLinks {
    const val POLICY = "https://sedsoftware.com/docs/tackle-policy.html"
    const val DELETION = "https://sedsoftware.com/docs/account-deletion.html"
    const val CHILD_SAFETY = "https://sedsoftware.com/docs/child-safety-standards.html"
    const val CONTACT = "mailto:info@sedsoftware.com"
    const val REPORT = "$CONTACT?subject=Tackle%20child%20safety%20concern"
}

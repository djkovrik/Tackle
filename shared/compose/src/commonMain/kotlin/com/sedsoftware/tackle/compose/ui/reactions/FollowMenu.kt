package com.sedsoftware.tackle.compose.ui.reactions

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

internal class FollowMenu {
    var current by mutableStateOf<Any?>(null)
        private set

    fun open() = Any().also { current = it }

    fun dismiss(opened: Any): Boolean {
        if (current !== opened) return false
        current = null
        return true
    }
}

package com.sedsoftware.tackle.compose.ui.media

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner

internal class TestAudioLifecycle : LifecycleOwner {
    override val lifecycle = LifecycleRegistry.createUnsafe(this).apply {
        currentState = Lifecycle.State.RESUMED
    }
}

@Composable
internal fun WithAudioLifecycle(owner: TestAudioLifecycle = remember { TestAudioLifecycle() }, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalLifecycleOwner provides owner, content = content)
}

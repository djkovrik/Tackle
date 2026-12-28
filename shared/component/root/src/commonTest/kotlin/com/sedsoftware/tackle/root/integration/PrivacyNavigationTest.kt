package com.sedsoftware.tackle.root.integration

import com.arkivanov.decompose.router.stack.active
import com.arkivanov.essenty.backhandler.BackDispatcher
import com.arkivanov.essenty.lifecycle.LifecycleRegistry
import com.arkivanov.essenty.lifecycle.destroy
import com.arkivanov.essenty.lifecycle.resume
import com.arkivanov.essenty.statekeeper.StateKeeperDispatcher
import com.sedsoftware.tackle.domain.ComponentOutput
import com.sedsoftware.tackle.root.PrivacyComponent.Action
import com.sedsoftware.tackle.root.PrivacyComponent.Stage
import com.sedsoftware.tackle.root.RootComponent
import com.sedsoftware.tackle.root.RootComponent.Child
import dev.mokkery.answering.calls
import dev.mokkery.answering.returns
import dev.mokkery.answering.throws
import dev.mokkery.every
import dev.mokkery.everySuspend
import dev.mokkery.matcher.any
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.TestDispatcher
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

internal class PrivacyNavigationTest : RootSessionFixture() {
    private val RootComponent.screen get() = assertIs<Child.Privacy>(childStack.active.instance).component
    private fun drain() = (rootDispatchers.main as TestDispatcher).scheduler.runCurrent()

    private fun open() {
        every { tools.supportsFirebaseDeletion } returns true
        everySuspend { tools.imageCacheBytes() } returns 1024L
        everySuspend { tools.stopPushForDeletion() } returns Unit
        everySuspend { tools.deleteWebPush() } returns Unit
        everySuspend { tools.deleteRelay() } returns Unit
        everySuspend { tools.deleteMessagingToken() } returns Unit
        everySuspend { tools.deleteInstallation() } returns Unit
        everySuspend { tools.discardReports() } returns Unit
        everySuspend { tools.clearImageCaches() } returns Unit
        everySuspend { tools.erasePrivateFiles() } returns Unit
        everySuspend { cleanupDatabase.eraseDatabase() } returns Unit
        everySuspend { oauth.revokeToken(any(), any(), any(), any()) } returns Unit
        mainOutput(ComponentOutput.ProfileTab.PreferencesRequested)
        component.onPrivacy()
        drain()
    }

    @Test
    fun cancelAndStaleConfirmationCannotEraseAndMailFailureIsRecoverable() {
        open()
        val screen = component.screen
        assertEquals(1024L, screen.model.value.cacheBytes)
        screen.onAction(Action.DEVICE)
        component.onBack()
        screen.onAction(Action.CONFIRM)
        assertEquals(Stage.IDLE, screen.model.value.stage)
        everySuspend { tools.openUrlAndAwaitResult(any()) } throws IllegalStateException()
        screen.onAction(Action.REPORT)
        drain()
        assertEquals(Stage.MAIL_FAILED, screen.model.value.stage)
        screen.onAction(Action.CANCEL)
        screen.onAction(Action.ACCOUNT)
        screen.onAction(Action.CANCEL)
        screen.onAction(Action.DEVICE)
        component.onBack()
        component.onBack()
        screen.onAction(Action.CONFIRM)
        assertEquals(0, settings.deletionStep)
        assertEquals("first", settings.token)
        assertIs<Child.Preferences>(component.childStack.active.instance)
    }

    @Test
    fun singleFlightRetryAndLocalOverrideEndAtAuthEvenWithSavedPrivateStack() {
        open()
        val saved = stateKeeper.save()
        val pending = CompletableDeferred<Unit>()
        var count = 0
        everySuspend { tools.deleteRelay() } calls { count++; pending.await() }
        val screen = component.screen
        screen.onAction(Action.DEVICE)
        screen.onAction(Action.CONFIRM)
        screen.onAction(Action.CONFIRM)
        drain()
        val deleting = component.screen
        deleting.onAction(Action.RETRY)
        component.openPushNotifications { true }
        component.onBack()
        assertEquals(Stage.DELETING, deleting.model.value.stage)
        assertEquals(1, count)
        pending.completeExceptionally(IllegalStateException())
        drain()
        assertEquals(Stage.PARTIAL, deleting.model.value.stage)
        deleting.onAction(Action.RETRY)
        drain()
        assertEquals(2, count)
        deleting.onAction(Action.LOCAL_ONLY)
        drain()
        assertIs<Child.Auth>(component.childStack.value.items.single().instance)
        assertEquals("", settings.token)
        assertEquals(0, settings.deletionStep)
        host.destroy()
        host = LifecycleRegistry()
        stateKeeper = StateKeeperDispatcher(saved)
        systemBack = BackDispatcher()
        val restored = createComponent()
        host.resume()
        assertIs<Child.Auth>(restored.childStack.value.items.single().instance)
    }

    @Test
    fun pendingCheckpointSupersedesSavedMainAndCompletesOnRestart() {
        open()
        val saved = stateKeeper.save()
        settings.deletionStep = 1
        host.destroy()
        host = LifecycleRegistry()
        stateKeeper = StateKeeperDispatcher(saved)
        systemBack = BackDispatcher()
        val restored = createComponent()
        host.resume()
        drain()
        assertIs<Child.Auth>(restored.childStack.value.items.single().instance)
        assertEquals("", settings.token)
        assertEquals(listOf("ready first"), sessions)
    }
}

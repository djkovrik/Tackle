package com.sedsoftware.tackle.root

import assertk.assertThat
import assertk.assertions.isEqualTo
import com.arkivanov.decompose.Child
import com.arkivanov.decompose.DefaultComponentContext
import com.arkivanov.decompose.router.stack.ChildStack
import com.arkivanov.decompose.value.MutableValue
import com.arkivanov.essenty.lifecycle.Lifecycle
import com.arkivanov.essenty.lifecycle.destroy
import com.arkivanov.mvikotlin.main.store.DefaultStoreFactory
import com.sedsoftware.tackle.domain.model.EditableProfile
import com.sedsoftware.tackle.domain.model.ProfileField
import com.sedsoftware.tackle.domain.model.ProfileUpdate
import com.sedsoftware.tackle.editor.EditorComponent
import com.sedsoftware.tackle.home.integration.HomeTabComponentPreview
import com.sedsoftware.tackle.main.MainComponent
import com.sedsoftware.tackle.main.integration.MainComponentPreview
import com.sedsoftware.tackle.profile.ProfileApi
import com.sedsoftware.tackle.profile.ProfileTabComponent
import com.sedsoftware.tackle.profile.integration.ProfileTabComponentDefault
import com.sedsoftware.tackle.profile.preferences.PreferencesComponent
import com.sedsoftware.tackle.root.WindowClose.Prompt
import com.sedsoftware.tackle.utils.test.ComponentTest
import dev.mokkery.answering.calls
import dev.mokkery.answering.returns
import dev.mokkery.every
import dev.mokkery.everySuspend
import dev.mokkery.matcher.any
import dev.mokkery.mock
import dev.mokkery.verify.VerifyMode.Companion.exactly
import dev.mokkery.verifySuspend
import kotlinx.coroutines.CompletableDeferred
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test

class WindowCloseTest : ComponentTest<ProfileTabComponent>() {
    private val api = mock<ProfileApi>()
    private val original = EditableProfile(note = "Original")
    private val draft = original.copy(note = "Edited")
    private val editor get() = component.editor
    private lateinit var close: WindowClose
    private lateinit var root: MutableValue<ChildStack<Int, RootComponent.Child>>
    private var exits = 0

    private fun preferences() = mock<PreferencesComponent> {
        every { model } returns MutableValue(PreferencesComponent.Model("owner"))
    }

    override fun createComponent() = ProfileTabComponentDefault(
        DefaultComponentContext(lifecycle), DefaultStoreFactory(), api, testDispatchers, "Alex", { componentOutput.add(it) },
    )

    @BeforeTest
    fun open() {
        everySuspend { api.supportsCollections() } returns false
        everySuspend { api.loadApproval() } returns false
        everySuspend { api.loadEditor() } returns snapshot(original)
        setUp()
        val main = MainComponentPreview(MainComponent.Child.ProfileTab(component))
        val route = RootComponent.Child.Main(main, preferences())
        root = MutableValue(ChildStack(active = Child.Created(configuration = 0, instance = route)))
        close = WindowClose(lifecycle, root)
        editor.onOpen()
    }

    @AfterTest
    fun release() {
        if (lifecycle.state != Lifecycle.State.DESTROYED) lifecycle.destroy()
        tearDown()
    }

    @Test
    fun changedPostAndRetainedProfileShareOneDecisionAndSendingNeverQueuesExit() {
        editor.onChange(draft)
        val post = mock<EditorComponent> {
            every { discardRequest } returns MutableValue(com.sedsoftware.tackle.editor.EditorCloseState.DiscardState())
            every { draftForClose(any()) } returns EditorComponent.Draft.Changed
        }
        val main = root.value.active.instance
        fun show(component: EditorComponent) {
            root.value = ChildStack(
                backStack = listOf(Child.Created(configuration = 0, instance = main)),
                active = Child.Created(configuration = 1, instance = RootComponent.Child.Editor(component)),
            )
        }
        show(post)
        request()
        val decision = close.prompt.value as Prompt.Confirm
        assertThat(decision.forms).isEqualTo(setOf(WindowClose.Form.Editor, WindowClose.Form.Profile))
        decision.stay()
        show(mock<EditorComponent> {
            every { discardRequest } returns MutableValue(com.sedsoftware.tackle.editor.EditorCloseState.DiscardState())
            every { draftForClose(any()) } returns EditorComponent.Draft.Sending
        })
        request()
        assertThat(close.prompt.value).isEqualTo(Prompt.Saving)
        show(post)
        decision.discard()
        assertThat(close.prompt.value).isEqualTo(Prompt.Idle)
        assertThat(exits).isEqualTo(0)
    }

    @Test
    fun twoEditorsOfTheSameKindKeepBothConsequencesAndOneDecision() {
        fun post() = RootComponent.Child.Editor(mock<EditorComponent> {
            every { discardRequest } returns MutableValue(com.sedsoftware.tackle.editor.EditorCloseState.DiscardState())
            every { draftForClose(any()) } returns EditorComponent.Draft.Changed
        })
        root.value = ChildStack(
            backStack = listOf(Child.Created(configuration = 1, instance = post())),
            active = Child.Created(configuration = 2, instance = post()),
        )
        request()
        val first = close.prompt.value as Prompt.Confirm
        assertThat(first.losses).isEqualTo(listOf(WindowClose.Form.Editor, WindowClose.Form.Editor))
        request()
        assertThat(close.prompt.value).isEqualTo(first)
        first.stay()
        first.discard()
        assertThat(exits).isEqualTo(0)
    }

    @Test
    fun untouchedProfileExitsWithoutWriting() {
        request()
        assertThat(exits).isEqualTo(1)
        verifySuspend(exactly(0)) { api.update(any(), any()) }
    }

    @Test
    fun cleanAndRevertedEditsExitOnceEvenIfHostReenters() {
        editor.onChange(draft)
        editor.onChange(original)
        close.request {
            exits++
            request()
        }
        assertThat(exits).isEqualTo(1)
        assertThat(close.prompt.value).isEqualTo(Prompt.Idle)
        verifySuspend(exactly(0)) { api.update(any(), any()) }
    }

    @Test
    fun incompleteFieldIsProtectedAndOnlyCurrentExplicitDiscardExits() {
        val incomplete = original.copy(fields = listOf(ProfileField(name = "Website")))
        editor.onChange(incomplete)
        val first = confirmation()
        request()
        assertThat(close.prompt.value).isEqualTo(first)
        first.stay()
        assertThat(close.prompt.value).isEqualTo(Prompt.Idle)
        assertThat(editor.model.value.profile).isEqualTo(incomplete)
        assertThat(editor.model.value.confirmDiscard).isEqualTo(false)
        val second = confirmation()
        first.discard()
        assertThat(exits).isEqualTo(0)
        second.discard()
        second.discard()
        assertThat(exits).isEqualTo(1)
        verifySuspend(exactly(0)) { api.update(any(), any()) }
    }

    @Test
    fun changingDraftAndRemovingRouteInvalidateConsent() {
        editor.onChange(draft)
        val old = confirmation()
        editor.onChange(draft.copy(note = "Newer"))
        old.discard()
        assertThat(close.prompt.value).isEqualTo(Prompt.Idle)
        val next = confirmation()
        root.value = ChildStack(active = Child.Created(configuration = 0, instance = RootComponent.Child.Preferences))
        next.discard()
        assertThat(exits).isEqualTo(0)
        request()
        assertThat(exits).isEqualTo(1)
    }

    @Test
    fun repeatedCloseDuringWriteAndRefreshNeverQueuesExitOrDuplicatesSave() {
        val write = CompletableDeferred<Unit>()
        val refresh = CompletableDeferred<ProfileApi.Snapshot>()
        everySuspend { api.update(ProfileUpdate(note = draft.note), false) } calls { write.await() }
        everySuspend { api.loadEditor() } calls { refresh.await() }
        editor.onChange(draft)
        val stale = confirmation()
        editor.onSave()
        stale.discard()
        request()
        request()
        assertThat(close.prompt.value).isEqualTo(Prompt.Saving)
        editor.onSave()
        editor.onRetry()
        write.complete(Unit)
        assertThat(close.prompt.value).isEqualTo(Prompt.Saving)
        request()
        assertThat(close.prompt.value).isEqualTo(Prompt.Saving)
        refresh.complete(snapshot(draft))
        assertThat(editor.model.value.saved).isEqualTo(true)
        assertThat(editor.model.value.dirty).isEqualTo(false)
        assertThat(close.prompt.value).isEqualTo(Prompt.Idle)
        assertThat(exits).isEqualTo(0)
        request()
        assertThat(exits).isEqualTo(1)
        verifySuspend(exactly(1)) { api.update(any(), any()) }
    }

    @Test
    fun rejectedDraftSurvivesCloseAndOnlyExplicitRetryWritesAgain() {
        val write = CompletableDeferred<Unit>()
        var writes = 0
        everySuspend { api.update(any(), any()) } calls {
            writes++
            write.await()
        }
        editor.onChange(draft)
        editor.onSave()
        request()
        assertThat(close.prompt.value).isEqualTo(Prompt.Saving)
        write.completeExceptionally(IllegalArgumentException("invalid profile"))
        assertThat(close.prompt.value).isEqualTo(Prompt.Idle)
        assertThat(editor.model.value.failed).isEqualTo(true)
        confirmation().stay()
        assertThat(editor.model.value.profile).isEqualTo(draft)
        assertThat(exits).isEqualTo(0)
        assertThat(writes).isEqualTo(1)
        everySuspend { api.update(any(), any()) } returns Unit
        everySuspend { api.loadEditor() } returns snapshot(draft)
        editor.onRetry()
        assertThat(editor.model.value.saved).isEqualTo(true)
        assertThat(exits).isEqualTo(0)
        verifySuspend(exactly(2)) { api.update(any(), any()) }
    }

    @Test
    fun closeReplacesTheProfilePromptAndStayRetainsTheDraft() {
        editor.onChange(draft)
        editor.onClose()
        assertThat(editor.model.value.confirmDiscard).isEqualTo(true)
        val decision = confirmation()
        assertThat(editor.model.value.confirmDiscard).isEqualTo(false)
        request()
        decision.stay()
        assertThat(editor.model.value.profile).isEqualTo(draft)
        assertThat(editor.model.value.dirty).isEqualTo(true)
        assertThat(close.prompt.value).isEqualTo(Prompt.Idle)
        assertThat(exits).isEqualTo(0)
        verifySuspend(exactly(0)) { api.update(any(), any()) }
    }

    @Test
    fun retainedProfileStillProtectsItsDraftWhenHomeIsActive() {
        val home = MainComponent.Child.HomeTab(HomeTabComponentPreview(emptyList()))
        val tab = MainComponent.Child.ProfileTab(component)
        val tabs = object : MainComponent by MainComponentPreview(home) {
            override val childStack = MutableValue(
                ChildStack<Int, MainComponent.Child>(
                    active = Child.Created(configuration = 1, instance = home),
                    backStack = listOf(Child.Created(configuration = 0, instance = tab)),
                )
            )
        }
        val main = RootComponent.Child.Main(tabs, preferences())
        root.value = ChildStack(active = Child.Created(configuration = 0, instance = main))
        editor.onChange(draft)
        confirmation().stay()
        assertThat(tabs.childStack.value.active.instance).isEqualTo(home)
        assertThat(editor.model.value.profile).isEqualTo(draft)
        assertThat(exits).isEqualTo(0)
    }

    @Test
    fun retryAfterFailedRefreshOnlyReadsAndNeverQueuesExit() {
        val refresh = CompletableDeferred<ProfileApi.Snapshot>()
        everySuspend { api.update(any(), any()) } returns Unit
        everySuspend { api.loadEditor() } calls { refresh.await() }
        editor.onChange(draft)
        editor.onSave()
        request()
        assertThat(close.prompt.value).isEqualTo(Prompt.Saving)
        assertThat(editor.model.value.profile).isEqualTo(draft)
        assertThat(editor.model.value.dirty).isEqualTo(false)
        refresh.completeExceptionally(IllegalStateException("read failed"))
        assertThat(editor.model.value.profile).isEqualTo(draft)
        assertThat(editor.model.value.readOnly).isEqualTo(true)
        assertThat(editor.model.value.refreshFailed).isEqualTo(true)
        assertThat(close.prompt.value).isEqualTo(Prompt.Idle)
        assertThat(exits).isEqualTo(0)
        val retry = CompletableDeferred<ProfileApi.Snapshot>()
        everySuspend { api.loadEditor() } calls { retry.await() }
        editor.onRetry()
        request()
        assertThat(close.prompt.value).isEqualTo(Prompt.Saving)
        retry.complete(snapshot(draft))
        assertThat(editor.model.value.saved).isEqualTo(true)
        assertThat(close.prompt.value).isEqualTo(Prompt.Idle)
        assertThat(exits).isEqualTo(0)
        request()
        assertThat(exits).isEqualTo(1)
        verifySuspend(exactly(1)) { api.update(any(), any()) }
        verifySuspend(exactly(3)) { api.loadEditor() }
    }

    @Test
    fun destroyedRootRejectsOutstandingAndNewRequests() {
        editor.onChange(draft)
        val pending = confirmation()
        lifecycle.destroy()
        pending.discard()
        request()
        assertThat(exits).isEqualTo(0)
        assertThat(close.prompt.value).isEqualTo(Prompt.Idle)
    }

    private fun snapshot(profile: EditableProfile) = ProfileApi.Snapshot(profile, false, 4, false)

    private fun request() = close.request { exits++ }

    private fun confirmation(): Prompt.Confirm {
        request()
        val decision = close.prompt.value as Prompt.Confirm
        assertThat(decision.forms).isEqualTo(setOf(WindowClose.Form.Profile))
        return decision
    }
}

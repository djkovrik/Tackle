package com.sedsoftware.tackle.root.integration

import com.arkivanov.mvikotlin.core.store.Store
import com.arkivanov.mvikotlin.core.store.StoreFactory
import com.arkivanov.mvikotlin.extensions.coroutines.coroutineExecutorFactory
import com.sedsoftware.tackle.domain.StoreCreate
import com.sedsoftware.tackle.domain.api.TackleDispatchers
import com.sedsoftware.tackle.root.PrivacyComponent.Action
import com.sedsoftware.tackle.root.PrivacyComponent.Model
import com.sedsoftware.tackle.root.PrivacyComponent.Stage
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal sealed interface PrivacyIntent {
    data class Choose(val action: Action) : PrivacyIntent
    data object Measure : PrivacyIntent
    data object Resume : PrivacyIntent
}

internal class PrivacyStoreProvider(
    private val factory: StoreFactory,
    private val manager: PrivacyManager,
    private val dispatchers: TackleDispatchers,
    private val erasing: Boolean,
) {
    @StoreCreate
    fun create(autoInit: Boolean = true): Store<PrivacyIntent, Model, Unit> =
        factory.create<PrivacyIntent, Work, Msg, Model, Unit>(
            name = "PrivacyStore",
            initialState = if (erasing) manager.initial().copy(stage = Stage.DELETING) else manager.initial(),
            autoInit = autoInit,
            executorFactory = coroutineExecutorFactory(dispatchers.main) {
                var running = false
                var measurement = 0
                onIntent<PrivacyIntent.Measure> {
                    val generation = ++measurement
                    launch {
                        val size = withContext(dispatchers.io) { manager.cacheBytes() }
                        if (generation == measurement) dispatch(Msg.Size(size))
                    }
                }
                onIntent<PrivacyIntent.Resume> {
                    if (state().stage == Stage.DELETING && !running) forward(Work.Erase(false))
                }
                onIntent<PrivacyIntent.Choose> {
                    if (running) return@onIntent
                    when (val work = state().stage.choose(it.action)) {
                        is Work.Show -> dispatch(Msg.Show(work.stage))
                        null -> Unit
                        else -> forward(work)
                    }
                }
                onAction<Work.Erase> {
                    running = true
                    dispatch(Msg.Show(Stage.DELETING))
                    launch {
                        val result = runCatching {
                            withContext(dispatchers.io) {
                                manager.start()
                                manager.erase(it.localOnly)
                            }
                        }
                        ensureActive()
                        val failure = result.getOrElse { Stage.LOCAL_FAILED }
                        if (failure == null) publish(Unit) else {
                            running = false
                            dispatch(Msg.Show(failure))
                        }
                    }
                }
                onAction<Work.Open> {
                    running = true
                    launch {
                        val next = manager.open(it.action)
                        ensureActive()
                        running = false
                        dispatch(Msg.Show(next))
                    }
                }
            },
            reducer = { msg ->
                when (msg) {
                    is Msg.Show -> copy(stage = msg.stage)
                    is Msg.Size -> copy(cacheBytes = msg.bytes)
                }
            },
        )

    private sealed interface Msg {
        data class Show(val stage: Stage) : Msg
        data class Size(val bytes: Long?) : Msg
    }
}

private sealed interface Work {
    data class Show(val stage: Stage) : Work
    data class Open(val action: Action) : Work
    data class Erase(val localOnly: Boolean) : Work
}

private fun Stage.choose(action: Action): Work? = when (this) {
    Stage.DELETING -> null
    Stage.LOCAL_FAILED, Stage.PARTIAL -> when {
        action == Action.RETRY -> Work.Erase(false)
        this == Stage.PARTIAL && action == Action.LOCAL_ONLY -> Work.Erase(true)
        else -> null
    }
    Stage.IDLE -> when (action) {
        Action.ACCOUNT -> Work.Show(Stage.CONFIRM_ACCOUNT)
        Action.DEVICE -> Work.Show(Stage.CONFIRM_DEVICE)
        Action.CONTACT, Action.REPORT, Action.POLICY, Action.CHILD_SAFETY, Action.DELETION -> Work.Open(action)
        else -> null
    }
    else -> when {
        action == Action.CANCEL -> Work.Show(Stage.IDLE)
        this == Stage.CONFIRM_ACCOUNT && action == Action.CONFIRM -> Work.Open(action)
        (this == Stage.CONFIRM_ACCOUNT || this == Stage.LINK_FAILED) && action == Action.ACCOUNT_SETTINGS -> Work.Open(action)
        else -> null
    }
}

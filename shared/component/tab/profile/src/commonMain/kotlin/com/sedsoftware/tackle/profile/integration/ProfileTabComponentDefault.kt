package com.sedsoftware.tackle.profile.integration

import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.childContext
import com.arkivanov.decompose.value.MutableValue
import com.arkivanov.decompose.value.Value
import com.arkivanov.essenty.lifecycle.Lifecycle
import com.arkivanov.essenty.lifecycle.doOnDestroy
import com.arkivanov.essenty.lifecycle.subscribe
import com.arkivanov.mvikotlin.core.instancekeeper.getStore
import com.arkivanov.mvikotlin.core.store.StoreFactory
import com.arkivanov.mvikotlin.extensions.coroutines.labelsChannel
import com.sedsoftware.tackle.domain.ComponentOutput
import com.sedsoftware.tackle.domain.api.TackleDispatchers
import com.sedsoftware.tackle.profile.ProfileApi
import com.sedsoftware.tackle.profile.ProfileEditorComponent
import com.sedsoftware.tackle.profile.ProfileTabComponent
import com.sedsoftware.tackle.profile.ProfileTabComponent.Approval
import com.sedsoftware.tackle.profile.domain.ProfileManager
import com.sedsoftware.tackle.profile.store.ApprovalStore
import com.sedsoftware.tackle.profile.store.ApprovalStoreProvider
import com.sedsoftware.tackle.utils.extension.asValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val accountAddress = Regex("""[\w]+(?:@[\p{L}\d](?:[\p{L}\d-]*[\p{L}\d])?(?:\.[\p{L}\d](?:[\p{L}\d-]*[\p{L}\d])?)+)?""")

class ProfileTabComponentDefault(
    componentContext: ComponentContext,
    storeFactory: StoreFactory,
    api: ProfileApi,
    dispatchers: TackleDispatchers,
    override val accountLabel: String,
    private val output: (ComponentOutput) -> Unit,
    private val current: () -> Boolean = { true },
    revisions: StateFlow<Long>? = null,
) : ProfileTabComponent, ComponentContext by componentContext {

    private val valid = MutableValue(current())
    override val sessionValid: Value<Boolean> = valid

    override fun canInteract(): Boolean =
        lifecycle.state == Lifecycle.State.RESUMED && valid.value && current()

    private fun navigate(event: ComponentOutput.ProfileTab) {
        if (canInteract()) output(event)
    }

    private val profileEditor = ProfileEditorComponentDefault(
        childContext(key = "Profile editor"), storeFactory, api, dispatchers, output, current,
    )

    override val editor: ProfileEditorComponent = profileEditor

    private val store: ApprovalStore = instanceKeeper.getStore {
        ApprovalStoreProvider(storeFactory, ProfileManager(api), dispatchers, current).create()
    }

    private val collectionsAvailable = MutableValue(false)
    override val supportsCollections: Value<Boolean> = collectionsAvailable

    init {
        val scope = CoroutineScope(dispatchers.main)
        if (revisions != null) scope.launch {
            revisions.collect {
                if (!current()) {
                    valid.value = false
                    profileEditor.invalidate()
                    collectionsAvailable.value = false
                }
            }
        }
        var lookup: kotlinx.coroutines.Job? = null
        lifecycle.subscribe(onResume = {
            lookup?.cancel()
            if (current()) lookup = scope.launch {
                val supported = withContext(dispatchers.io) {
                    runCatching { api.supportsCollections() }
                        .onFailure { if (it is CancellationException) throw it }
                        .getOrDefault(false)
                }
                if (current()) collectionsAvailable.value = supported
            }
        })
        val labels = store.labelsChannel(scope)
        scope.launch {
            for (error in labels) if (current()) output(ComponentOutput.Common.ErrorCaught(error))
        }
        lifecycle.doOnDestroy { scope.cancel() }
        store.init()
    }

    override val approval: Value<Approval> = store.asValue()

    override fun onApprovalChange(locked: Boolean) {
        if (canInteract()) store.accept(ApprovalStore.Intent.Change(locked))
    }

    override fun onApprovalRetry() {
        if (canInteract()) store.accept(ApprovalStore.Intent.Retry)
    }

    override fun onProfileClick() = navigate(ComponentOutput.ProfileTab.OwnProfileRequested)

    override fun onEndorsementsClick() = navigate(ComponentOutput.ProfileTab.EndorsementsRequested)

    override fun onFeaturedTagsClick() = navigate(ComponentOutput.ProfileTab.FeaturedTagsRequested)

    override fun onFollowedTagsClick() = navigate(ComponentOutput.ProfileTab.FollowedTagsRequested)

    override fun onCollectionsClick() {
        if (supportsCollections.value) navigate(ComponentOutput.ProfileTab.CollectionsRequested)
    }

    override fun onPreferencesClick() = navigate(ComponentOutput.ProfileTab.PreferencesRequested)
    override fun onFiltersClick() = navigate(ComponentOutput.ProfileTab.FiltersRequested)

    override fun onModerationClick() = navigate(ComponentOutput.ProfileTab.ModerationRequested)

    override fun onAddressSubmit(address: String): Boolean {
        val acct = address.trim().removePrefix("@")
        if (!canInteract() || !accountAddress.matches(acct)) return false
        navigate(ComponentOutput.ProfileTab.AddressRequested(acct))
        return true
    }

    override fun onLogoutClick() {
        navigate(ComponentOutput.ProfileTab.LogoutRequested)
    }
}

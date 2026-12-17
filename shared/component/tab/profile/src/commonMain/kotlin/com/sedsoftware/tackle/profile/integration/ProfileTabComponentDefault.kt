package com.sedsoftware.tackle.profile.integration

import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.childContext
import com.arkivanov.decompose.value.MutableValue
import com.arkivanov.decompose.value.Value
import com.arkivanov.essenty.lifecycle.doOnDestroy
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
) : ProfileTabComponent, ComponentContext by componentContext {

    override val editor: ProfileEditorComponent = ProfileEditorComponentDefault(
        childContext(key = "Profile editor"), storeFactory, api, dispatchers, output,
    )

    private val store: ApprovalStore = instanceKeeper.getStore {
        ApprovalStoreProvider(storeFactory, ProfileManager(api), dispatchers).create()
    }

    private val collectionsAvailable = MutableValue(false)
    override val supportsCollections: Value<Boolean> = collectionsAvailable

    init {
        val scope = CoroutineScope(dispatchers.main)
        scope.launch {
            collectionsAvailable.value = withContext(dispatchers.io) {
                runCatching { api.supportsCollections() }
                    .onFailure { if (it is CancellationException) throw it }
                    .getOrDefault(false)
            }
        }
        val labels = store.labelsChannel(scope)
        scope.launch {
            for (error in labels) output(ComponentOutput.Common.ErrorCaught(error))
        }
        lifecycle.doOnDestroy { scope.cancel() }
        store.init()
    }

    override val approval: Value<Approval> = store.asValue()

    override fun onApprovalChange(locked: Boolean) = store.accept(ApprovalStore.Intent.Change(locked))

    override fun onApprovalRetry() = store.accept(ApprovalStore.Intent.Retry)

    override fun onProfileClick() = output(ComponentOutput.ProfileTab.OwnProfileRequested)

    override fun onEndorsementsClick() = output(ComponentOutput.ProfileTab.EndorsementsRequested)

    override fun onFeaturedTagsClick() = output(ComponentOutput.ProfileTab.FeaturedTagsRequested)

    override fun onFollowedTagsClick() = output(ComponentOutput.ProfileTab.FollowedTagsRequested)

    override fun onCollectionsClick() {
        if (supportsCollections.value) output(ComponentOutput.ProfileTab.CollectionsRequested)
    }

    override fun onPreferencesClick() = output(ComponentOutput.ProfileTab.PreferencesRequested)
    override fun onFiltersClick() = output(ComponentOutput.ProfileTab.FiltersRequested)

    override fun onModerationClick() = output(ComponentOutput.ProfileTab.ModerationRequested)

    override fun onAddressSubmit(address: String): Boolean {
        val acct = address.trim().removePrefix("@")
        if (!accountAddress.matches(acct)) return false
        output(ComponentOutput.ProfileTab.AddressRequested(acct))
        return true
    }

    override fun onLogoutClick() {
        output(ComponentOutput.ProfileTab.LogoutRequested)
    }
}

package com.sedsoftware.tackle.root

import com.sedsoftware.tackle.discover.discovery.DiscoveryComponent
import com.sedsoftware.tackle.discover.collections.CollectionsComponent
import com.sedsoftware.tackle.profile.preferences.PreferencesComponent
import com.sedsoftware.tackle.profile.safety.FiltersComponent
import com.sedsoftware.tackle.profile.safety.ModerationComponent
import com.sedsoftware.tackle.quotes.QuotesComponent
import com.arkivanov.decompose.router.slot.ChildSlot
import com.arkivanov.decompose.router.stack.ChildStack
import com.arkivanov.decompose.value.Value
import com.arkivanov.essenty.backhandler.BackHandlerOwner
import com.sedsoftware.tackle.auth.AuthComponent
import com.sedsoftware.tackle.domain.TackleException
import com.sedsoftware.tackle.editor.EditComponent
import com.sedsoftware.tackle.editor.EditorComponent
import com.sedsoftware.tackle.inbox.InboxComponent
import com.sedsoftware.tackle.instance.InstanceComponent
import com.sedsoftware.tackle.main.MainComponent
import com.sedsoftware.tackle.main.alternatetext.AlternateTextComponent
import com.sedsoftware.tackle.main.viewmedia.ViewMediaComponent
import com.sedsoftware.tackle.scheduled.ScheduledComponent
import com.sedsoftware.tackle.statuslist.StatusListComponent
import com.sedsoftware.tackle.thread.ThreadComponent
import kotlinx.coroutines.flow.Flow

interface RootComponent : BackHandlerOwner {

    val childStack: Value<ChildStack<*, Child>>
    val windowClose: WindowClose

    val alternateTextDialog: Value<ChildSlot<*, AlternateTextComponent>>

    val historyDialog: Value<ChildSlot<*, HistoryComponent>>

    val errorMessages: Flow<TackleException>

    fun onPrivacy() = Unit
    fun onBack()

    /** Recheck the installation after authentication, immediately before opening the tab. */
    fun openPushNotifications(isCurrent: () -> Boolean)

    sealed class Child {
        data class Auth(val component: AuthComponent) : Child()
        data class Main(val component: MainComponent, val preferences: PreferencesComponent) : Child()
        data object Preferences : Child()
        data class Privacy(val component: PrivacyComponent) : Child()
        data class Scheduled(val component: ScheduledComponent) : Child()
        data class Editor(val component: EditorComponent, val direct: Boolean = false) : Child()
        data class ViewImage(val component: ViewMediaComponent) : Child()
        data class ViewVideo(val component: ViewMediaComponent) : Child()
        data class Quotes(val component: QuotesComponent) : Child()
        data class Reactions(val component: ReactionsComponent) : Child()
        data class Filters(val component: FiltersComponent) : Child()
        data class Moderation(val component: ModerationComponent) : Child()
        data class FeaturedTags(val component: FeaturedTagsComponent) : Child()
        data class AccountProfile(val component: AccountProfileComponent) : Child()
        data class Edit(val component: EditComponent) : Child()
        data class Inbox(val component: InboxComponent) : Child()
        data class Instance(val component: InstanceComponent) : Child()
        data class Thread(val component: ThreadComponent) : Child()
        data class Lists(val component: ListsComponent) : Child()
        data class FollowedTags(val component: DiscoveryComponent) : Child()
        data class Collections(val component: CollectionsComponent, val onAccount: (String) -> Unit) : Child()
        data class ViewTimeline(
            val component: StatusListComponent,
            val title: String = "",
            val tag: DiscoveryComponent? = null,
        ) : Child()
    }
}

package com.sedsoftware.tackle.root.integration

import com.arkivanov.decompose.value.MutableValue
import com.arkivanov.decompose.value.Value
import com.sedsoftware.tackle.domain.model.FollowOptions
import com.sedsoftware.tackle.domain.model.type.ProfileSection
import com.sedsoftware.tackle.domain.model.type.Timeline
import com.sedsoftware.tackle.root.AccountProfileComponent
import com.sedsoftware.tackle.root.ProfileList
import com.sedsoftware.tackle.root.FeaturedTagsComponent
import com.sedsoftware.tackle.root.ReactionsComponent
import com.sedsoftware.tackle.statuslist.StatusListComponent
import com.sedsoftware.tackle.statuslist.integration.StatusListComponentPreview

class ReactionsComponentPreview(model: ReactionsComponent.Model) : ReactionsComponent {
    override val model: Value<ReactionsComponent.Model> = MutableValue(model)
    override fun onBack() = Unit
    override fun onRetry() = Unit
    override fun onLoadMore() = Unit
    override fun onAccountClick(id: String, rowOffsetPx: Int?) = Unit
    override fun onRowRestored(row: ReactionsComponent.ReturnRow) = Unit
    override fun onAdd(address: String, source: ReactionsComponent.Model) = Unit
    override fun onRemove(id: String, source: ReactionsComponent.Model) = Unit
    override fun onRetryChange(source: ReactionsComponent.Model) = Unit
    override fun onOpenAdd() = Unit
    override fun onCancelAdd(source: ReactionsComponent.Model) = Unit
    override fun onEditDraft(text: String, source: ReactionsComponent.Model) = Unit
    override fun onCancelRemove(source: ReactionsComponent.Model) = Unit
    override fun onConfirmRemove(id: String, source: ReactionsComponent.Model) = Unit
}

class FeaturedTagsComponentPreview(model: FeaturedTagsComponent.Model) : FeaturedTagsComponent {
    override val model: Value<FeaturedTagsComponent.Model> = MutableValue(model)
    override fun onBack() = Unit
    override fun onRetry() = Unit
    override fun onAdd(name: String, source: FeaturedTagsComponent.Model) = Unit
    override fun onRemove(id: String, source: FeaturedTagsComponent.Model) = Unit
    override fun onRetryChange(source: FeaturedTagsComponent.Model) = Unit
    override fun onOpenAdd() = Unit
    override fun onCancelAdd(source: FeaturedTagsComponent.Model) = Unit
    override fun onEditDraft(text: String, source: FeaturedTagsComponent.Model) = Unit
    override fun onCancelRemove(source: FeaturedTagsComponent.Model) = Unit
    override fun onConfirmRemove(id: String, source: FeaturedTagsComponent.Model) = Unit
    override fun onSuggestion(name: String, source: FeaturedTagsComponent.Model) = Unit
}

class AccountProfileComponentPreview(model: AccountProfileComponent.Model) : AccountProfileComponent {
    override fun onFollow(source: AccountProfileComponent.Model) = Unit
    override fun onUnfollow(source: AccountProfileComponent.Model) = Unit
    override fun onRetryChange(source: AccountProfileComponent.Model) = Unit
    override fun onOpenOptions(source: AccountProfileComponent.Model) = Unit
    override fun onEditOptions(options: FollowOptions, source: AccountProfileComponent.Model) = Unit
    override fun onSaveOptions(source: AccountProfileComponent.Model) = Unit
    override fun onCloseOptions(source: AccountProfileComponent.Model) = Unit
    override fun onDetail(action: com.sedsoftware.tackle.root.DetailAction, source: AccountProfileComponent.Model) = Unit
    override fun onEditNote(text: String, source: AccountProfileComponent.Model) = Unit
    override fun onFamiliarClick(id: String, source: AccountProfileComponent.Model, offset: Int) = Unit
    override fun onRetryRelationship(source: AccountProfileComponent.Model) = Unit
    override fun onRetryFamiliar(source: AccountProfileComponent.Model) = Unit
    override fun onMovedClick(scrollPx: Int, visit: Int) = Unit
    override fun onMovedRestored() = Unit
    override fun onCollectionsClick() = Unit
    override fun onFeaturedTagClick(tag: String, source: AccountProfileComponent.Model, offset: Int) = Unit
    override fun onReaderBlocksChanged(accountId: String) = Unit
    override fun onProfileList(list: ProfileList?, source: AccountProfileComponent.Model) = Unit
    override fun onProfileFocusRestored(source: AccountProfileComponent.Model) = Unit
    override fun onListsClick() = Unit
    override fun onSafetyClick() = Unit
    override fun onSectionClick(section: ProfileSection, source: AccountProfileComponent.Model) = Unit
    override fun isCurrentSection(source: AccountProfileComponent.Model) = true
    private val feed = model.feed ?: model.account?.let {
        StatusListComponentPreview(timeline = Timeline.Account(it.id, model.section), emptyPlaceholderVisible = true)
    }
    override val retainedFeeds: Collection<StatusListComponent> = listOfNotNull(feed)
    override val model: Value<AccountProfileComponent.Model> = MutableValue(model.copy(feed = feed))
    override fun onBack() = Unit
    override fun onCoverFailed(url: String) = Unit
    override fun onRetry(source: AccountProfileComponent.Model) = Unit
}

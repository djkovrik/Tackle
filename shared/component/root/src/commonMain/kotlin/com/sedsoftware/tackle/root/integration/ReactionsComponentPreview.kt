package com.sedsoftware.tackle.root.integration

import com.arkivanov.decompose.value.MutableValue
import com.arkivanov.decompose.value.Value
import com.sedsoftware.tackle.domain.model.FollowOptions
import com.sedsoftware.tackle.domain.model.type.ProfileSection
import com.sedsoftware.tackle.root.AccountProfileComponent
import com.sedsoftware.tackle.root.FeaturedTagsComponent
import com.sedsoftware.tackle.root.ReactionsComponent

class ReactionsComponentPreview(model: ReactionsComponent.Model) : ReactionsComponent {
    override val model: Value<ReactionsComponent.Model> = MutableValue(model)
    override fun onBack() = Unit
    override fun onRetry() = Unit
    override fun onLoadMore() = Unit
    override fun onAccountClick(id: String, rowOffsetPx: Int?) = Unit
    override fun onRowRestored(row: ReactionsComponent.ReturnRow) = Unit
    override fun onAdd(address: String) = Unit
    override fun onRemove(id: String) = Unit
    override fun onRetryChange() = Unit
}

class FeaturedTagsComponentPreview(model: FeaturedTagsComponent.Model) : FeaturedTagsComponent {
    override val model: Value<FeaturedTagsComponent.Model> = MutableValue(model)
    override fun onBack() = Unit
    override fun onRetry() = Unit
    override fun onAdd(name: String) = Unit
    override fun onRemove(id: String) = Unit
    override fun onRetryChange() = Unit
}

class AccountProfileComponentPreview(model: AccountProfileComponent.Model) : AccountProfileComponent {
    override fun onFollow() = Unit
    override fun onUnfollow() = Unit
    override fun onFollowOptions(options: FollowOptions) = Unit
    override fun onRemoveFollower() = Unit
    override fun onSaveNote(note: String) = Unit
    override fun onFamiliarClick(id: String) = Unit
    override fun onRetryChange() = Unit
    override fun onRetryRelationship(source: AccountProfileComponent.Model) = Unit
    override fun onRetryFamiliar(source: AccountProfileComponent.Model) = Unit
    override fun onMovedClick(scrollPx: Int, visit: Int) = Unit
    override fun onMovedRestored() = Unit
    override fun onCollectionsClick() = Unit
    override fun onFeaturedTagClick(tag: String) = Unit
    override fun onListsClick() = Unit
    override fun onSafetyClick() = Unit
    override fun onSectionClick(section: ProfileSection) = Unit
    override val model: Value<AccountProfileComponent.Model> = MutableValue(model)
    override fun onBack() = Unit
    override fun onCoverFailed(url: String) = Unit
    override fun onRetry(source: AccountProfileComponent.Model) = Unit
}

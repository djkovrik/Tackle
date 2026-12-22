package com.sedsoftware.tackle.quotes.integration

import com.arkivanov.decompose.value.MutableValue
import com.arkivanov.decompose.value.Value
import com.sedsoftware.tackle.quotes.QuotesComponent

class QuotesComponentPreview(model: QuotesComponent.Model) : QuotesComponent {
    override val model: Value<QuotesComponent.Model> = MutableValue(model)
    override fun refreshAfterSafetyChange() = Unit
    override fun updateStatus(status: com.sedsoftware.tackle.domain.model.Status) = Unit
    override fun onBack() = Unit
    override fun onRetry() = Unit
    override fun onLoadMore() = Unit
    override fun onStatusClick(id: String) = Unit
    override fun onRevoke(id: String) = Unit
    override fun onConfirmRevoke(confirmation: QuotesComponent.Confirmation) = Unit
    override fun onDismissRevoke(confirmation: QuotesComponent.Confirmation) = Unit
    override fun onRetryRevoke(failure: QuotesComponent.Failure) = Unit
    override fun onPolicyChange(policy: String) = Unit
}

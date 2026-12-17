package com.sedsoftware.tackle.quotes.integration

import com.arkivanov.decompose.value.MutableValue
import com.arkivanov.decompose.value.Value
import com.sedsoftware.tackle.quotes.QuotesComponent

class QuotesComponentPreview(model: QuotesComponent.Model) : QuotesComponent {
    override val model: Value<QuotesComponent.Model> = MutableValue(model)
    override fun onBack() = Unit
    override fun onRetry() = Unit
    override fun onLoadMore() = Unit
    override fun onStatusClick(id: String) = Unit
    override fun onRevoke(id: String) = Unit
    override fun onConfirmRevoke() = Unit
    override fun onDismissRevoke() = Unit
    override fun onPolicyChange(policy: String) = Unit
}

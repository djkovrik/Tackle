package com.sedsoftware.tackle.root.integration

import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.router.slot.ChildSlot
import com.arkivanov.decompose.router.slot.SlotNavigation
import com.arkivanov.decompose.router.slot.activate
import com.arkivanov.decompose.router.slot.childSlot
import com.arkivanov.decompose.router.slot.dismiss
import com.arkivanov.decompose.value.Value
import com.arkivanov.essenty.lifecycle.doOnDestroy
import com.sedsoftware.tackle.domain.ComponentOutput
import com.sedsoftware.tackle.main.alternatetext.AlternateTextComponent
import com.sedsoftware.tackle.main.alternatetext.integration.AlternateTextComponentDefault
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

internal class AlternateTextSlot(context: ComponentContext, scope: CoroutineScope) {
    private class AlternateTextConfig(val request: ComponentOutput.SingleStatus.AlternateTextClicked)

    private val navigation: SlotNavigation<AlternateTextConfig> = SlotNavigation<AlternateTextConfig>()

    val dialog: Value<ChildSlot<*, AlternateTextComponent>> =
        context.childSlot(
            source = navigation,
            // A restored sheet would bypass the current post, filters and session.
            serializer = null,
            key = "AlternateText",
            handleBackButton = true,
        ) { config, childComponentContext ->
            val watch = config.request.active?.let { active ->
                scope.launch {
                    active.first { !it }
                    dismissDescriptions(config)
                }
            }
            childComponentContext.lifecycle.doOnDestroy { watch?.cancel() }
            AlternateTextComponentDefault(
                componentContext = childComponentContext,
                alternateText = config.request.alternateText,
                mediaType = config.request.mediaType,
                onDismissed = { dismissDescriptions(config) },
            )
        }
    private fun dismissDescriptions(config: AlternateTextConfig) {
        if (dialog.value.child?.configuration === config) navigation.dismiss()
    }

    fun invalidate(id: String) {
        val sheet = dialog.value.child?.configuration as? AlternateTextConfig ?: return
        // Legacy requests without a source cannot be revalidated.
        if (sheet.request.statusId == null || sheet.request.statusId == id) dismissDescriptions(sheet)
    }

    fun show(request: ComponentOutput.SingleStatus.AlternateTextClicked) {
        if (request.active?.value == false) return
        val descriptions = request.alternateText.descriptions.filter { it.text.isNotBlank() }
        if (descriptions.isEmpty()) return
        val payload = request.alternateText.copy(descriptions = descriptions)
        navigation.activate(AlternateTextConfig(request.copy(alternateText = payload)))
    }

    fun dismiss() = navigation.dismiss()
}

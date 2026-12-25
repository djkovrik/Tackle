package com.sedsoftware.tackle.editor.store

import com.sedsoftware.tackle.editor.ScheduleRequest
import com.sedsoftware.tackle.editor.PostSchedule
import com.sedsoftware.tackle.editor.extension.hasRecipient
import com.sedsoftware.tackle.domain.model.type.StatusVisibility
import com.sedsoftware.tackle.domain.model.QuoteTarget
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flowOn
import com.arkivanov.mvikotlin.core.store.Store
import com.arkivanov.mvikotlin.core.store.StoreFactory
import com.arkivanov.mvikotlin.extensions.coroutines.coroutineExecutorFactory
import com.sedsoftware.tackle.domain.StoreCreate
import com.sedsoftware.tackle.domain.TackleException
import com.sedsoftware.tackle.domain.model.CustomEmoji
import com.sedsoftware.tackle.domain.model.Instance
import com.sedsoftware.tackle.domain.model.NewStatusBundle
import com.sedsoftware.tackle.domain.model.ScheduledStatus
import com.sedsoftware.tackle.domain.model.Status
import com.sedsoftware.tackle.domain.model.UserPreferences
import com.sedsoftware.tackle.editor.domain.EditorManager
import com.sedsoftware.tackle.editor.poll.model.acceptsPoll
import com.sedsoftware.tackle.editor.domain.remaining
import com.sedsoftware.tackle.editor.extension.insertion
import com.sedsoftware.tackle.editor.extension.hintRange
import kotlinx.coroutines.isActive
import com.sedsoftware.tackle.editor.extension.hasScheduledDate
import com.sedsoftware.tackle.editor.extension.insertEmoji
import com.sedsoftware.tackle.editor.extension.insertHint
import com.sedsoftware.tackle.editor.model.EditorInputHintItem
import com.sedsoftware.tackle.editor.model.EditorInputHintRequest
import com.sedsoftware.tackle.editor.store.EditorStore.Intent
import com.sedsoftware.tackle.editor.store.EditorStore.Label
import com.sedsoftware.tackle.editor.store.EditorStore.State
import com.sedsoftware.tackle.utils.extension.unwrap
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.coroutines.CoroutineContext

internal class EditorStoreProvider(
    private val storeFactory: StoreFactory,
    private val manager: EditorManager,
    private val mainContext: CoroutineContext,
    private val ioContext: CoroutineContext,
    private val initialText: String = "",
    private val target: QuoteTarget? = null,
    private val fixedDirect: Boolean = false,
    private val preferences: UserPreferences = UserPreferences(),
    private val currentSession: () -> Boolean = { true },
) {
    @StoreCreate
    fun create(autoInit: Boolean = true): EditorStore =
        object : EditorStore, Store<Intent, State, Label> by storeFactory.create<Intent, Nothing, Msg, State, Label>(
            name = "EditorStore",
            initialState = State(
                statusText = initialText,
                sensitive = preferences.sensitive,
                quoteApprovalPolicy = preferences.quoteApprovalPolicy?.takeIf { it in quotePolicies },
                statusTextSelection = initialText.length to initialText.length,
            ),
            autoInit = autoInit,
            executorFactory = coroutineExecutorFactory(mainContext) {
                var observation: Job? = null
                var suggestionJob: Job? = null

                onIntent<Intent.FetchCachedInstanceInfo> {
                    observation?.cancel()
                    observation = launch {
                        manager.getCachedInstanceInfo()
                            .distinctUntilChanged()
                            .flowOn(ioContext)
                            .catch { publish(Label.ErrorCaught(it)) }
                            .collect { cached ->
                                dispatch(Msg.CachedInstanceLoaded(cached))
                                publish(Label.InstanceConfigLoaded(cached.config))
                            }
                    }
                }

                onIntent<Intent.WarningChanged> {
                    dispatch(Msg.WarningChanged(it.text))
                }

                onIntent<Intent.DismissHints> {
                    suggestionJob?.cancel()
                    dispatch(Msg.DismissHints)
                }

                onIntent<Intent.OnTextInput> { input ->
                    suggestionJob?.cancel()
                    val request = manager.checkForInputHint(input.text, input.selection)
                    dispatch(Msg.TextInput(input.text, input.selection, request))
                    publish(Label.TextUpdated(state().statusText))
                    if (request != EditorInputHintRequest.None) {
                        suggestionJob = launch {
                            delay(manager.getInputHintDelay())
                            if (!currentSession()) return@launch
                            fun current() = isActive && currentSession() && state().currentSuggestionRequest == request
                            manager.observeHints(request)
                                .flowOn(ioContext)
                                .catch { if (current()) publish(Label.ErrorCaught(it)) }
                                .collect { if (current()) dispatch(Msg.SuggestionsLoaded(it)) }
                        }
                    }
                }

                onIntent<Intent.OnInputHintSelected> { selection ->
                    // Each search maps fresh items. A retained action from an earlier
                    // query must not select even an equal result from the new search.
                    if (currentSession() && state().suggestions.any { item -> item === selection.hint }) {
                        dispatch(Msg.InputHintSelected(selection.hint))
                        if (state().insertionOverflow == 0) suggestionJob?.cancel()
                        publish(Label.TextUpdated(state().statusText))
                    }
                }

                onIntent<Intent.OnEmojiSelected> {
                    if (currentSession()) {
                        dispatch(Msg.EmojiSelected(it.emoji))
                        if (state().insertionOverflow == 0) suggestionJob?.cancel()
                        publish(Label.TextUpdated(state().statusText))
                    }
                }

                onIntent<Intent.OpenSchedule> {
                    if (state().editable() && state().scheduleRequest == null) dispatch(Msg.ScheduleOpened(manager.openSchedule()))
                }
                onIntent<Intent.DismissSchedule> {
                    if (state().scheduleRequest === it.request) dispatch(Msg.ScheduleClosed(state().schedule))
                }
                onIntent<Intent.ApplySchedule> {
                    if (state().editable() && state().scheduleRequest === it.request) {
                        manager.applySchedule(it.request, it.local)?.let { schedule -> dispatch(Msg.ScheduleClosed(schedule)) }
                    }
                }
                onIntent<Intent.ResetSchedule> {
                    if (state().editable() && state().scheduleRequest == null && state().schedule === it.schedule) {
                        dispatch(Msg.ScheduleClosed(null))
                    }
                }

                onIntent<Intent.QuoteUnavailable> { dispatch(Msg.QuoteUnavailable) }

                onIntent<Intent.OnQuotePolicySelected> {
                    if (state().sourceUnavailable) return@onIntent
                    if (state().quotesSupported && !state().sendingActive && it.policy in quotePolicies) {
                        dispatch(Msg.QuotePolicySelected(it.policy))
                    }
                }

                onIntent<Intent.SendStatus> {
                    val draft = state()
                    if (!draft.editable() || draft.scheduleRequest != null || !draft.withinLimit) return@onIntent
                    if (fixedDirect && it.bundle.visibility != StatusVisibility.DIRECT) return@onIntent
                    if (it.bundle.visibility == StatusVisibility.DIRECT && it.textRevision != draft.textRevision) return@onIntent
                    if (!draft.allowsSubmission(it.bundle) || it.bundle.scheduledAt != draft.schedule?.instant) return@onIntent
                    if (draft.remaining(it.bundle.status, it.bundle.spoilerText) < 0) return@onIntent
                    val submission = state().pendingSubmission?.takeIf { previous -> previous == it.bundle } ?: it.bundle
                    dispatch(Msg.TryToSendStatus(submission))
                    launch {
                        val onFailure: (Throwable) -> Unit = { error ->
                            dispatch(Msg.StatusSendFailed)
                            val failure = if (error is TackleException.NetworkException) {
                                TackleException.PostSubmissionUnconfirmed(error)
                            } else error
                            publish(Label.ErrorCaught(failure))
                        }
                        if (submission.hasScheduledDate) {
                            unwrap(
                                result = withContext(ioContext) {
                                    if (!currentSession()) return@withContext Result.failure<ScheduledStatus>(
                                        IllegalStateException("Session changed")
                                    )
                                    manager.sendScheduledStatus(submission)
                                },
                                onSuccess = { status: ScheduledStatus ->
                                    dispatch(Msg.StatusSent)
                                    publish(Label.ScheduledStatusSent(status))
                                },
                                onError = onFailure,
                            )
                        } else {
                            unwrap(
                                result = withContext(ioContext) {
                                    if (currentSession()) manager.sendStatus(submission)
                                    else Result.failure(IllegalStateException("Session changed"))
                                },
                                onSuccess = { status: Status ->
                                    dispatch(Msg.StatusSent)
                                    publish(Label.StatusSent(status))
                                },
                                onError = onFailure,
                            )
                        }
                    }
                }
            },
            reducer = { msg ->
                when (msg) {
                    is Msg.CachedInstanceLoaded -> copy(
                        instanceInfo = msg.instance,
                        instanceInfoLoaded = true,
                        statusCharactersLimit = msg.instance.config.statuses.maxCharacters,
                    ).recount()

                    is Msg.WarningChanged -> copy(spoilerText = msg.text).recount()

                    is Msg.TextInput -> copy(
                        statusText = msg.text,
                        textRevision = if (statusText == msg.text) textRevision else textRevision + 1,
                        statusTextSelection = msg.selection,
                        statusCharactersLeft = if (statusText == msg.text) statusCharactersLeft else remaining(msg.text),
                        currentSuggestionRequest = msg.request,
                        suggestions = emptyList(),
                        insertionOverflow = 0,
                    )

                    is Msg.EmojiSelected -> insertEmoji(msg.emoji)
                    is Msg.InputHintSelected -> insertHint(msg.hint)
                    Msg.DismissHints -> copy(
                        currentSuggestionRequest = EditorInputHintRequest.None,
                        suggestions = emptyList(),
                        insertionOverflow = 0,
                    )

                    is Msg.SuggestionsLoaded -> {
                        val cursor = statusTextSelection.second
                        val range = statusText.hintRange(cursor)
                        if (range == null) this else {
                            val prefix = statusText.substring(range.first, cursor)
                            val word = statusText.substring(range)
                            copy(suggestions = msg.suggestions.distinctBy { it.insertion }.filter {
                                it.insertion.startsWith(prefix, ignoreCase = true) && it.insertion != word
                            })
                        }
                    }

                    is Msg.ScheduleOpened -> copy(scheduleRequest = msg.request)
                    is Msg.ScheduleClosed -> copy(scheduleRequest = null, schedule = msg.schedule)

                    Msg.QuoteUnavailable -> copy(sourceUnavailable = true)
                    is Msg.QuotePolicySelected -> copy(quoteApprovalPolicy = msg.policy, policySelected = msg.policy != null)

                    is Msg.TryToSendStatus -> copy(
                        currentSuggestionRequest = EditorInputHintRequest.None,
                        suggestions = emptyList(),
                        insertionOverflow = 0,
                        pendingSubmission = msg.submission,
                        sendingActive = true,
                    )

                    is Msg.StatusSent -> copy(
                        pendingSubmission = null,
                        spoilerText = "",
                        statusText = "",
                        statusTextSelection = (0 to 0),
                        statusCharactersLeft = statusCharactersLimit,
                        suggestions = emptyList(),
                        currentSuggestionRequest = EditorInputHintRequest.None,
                        schedule = null,
                    )

                    is Msg.StatusSendFailed -> copy(
                        sendingActive = false,
                    )
                }
            }
        ) {}

    private sealed interface Msg {
        data class CachedInstanceLoaded(val instance: Instance) : Msg
        data class WarningChanged(val text: String) : Msg
        data class TextInput(val text: String, val selection: Pair<Int, Int>, val request: EditorInputHintRequest) : Msg
        data class EmojiSelected(val emoji: CustomEmoji) : Msg
        data object DismissHints : Msg
        data class SuggestionsLoaded(val suggestions: List<EditorInputHintItem>) : Msg
        data class InputHintSelected(val hint: EditorInputHintItem) : Msg
        data class ScheduleOpened(val request: ScheduleRequest) : Msg
        data class ScheduleClosed(val schedule: PostSchedule?) : Msg
        data object QuoteUnavailable : Msg
        data class QuotePolicySelected(val policy: String?) : Msg
        data class TryToSendStatus(val submission: NewStatusBundle) : Msg
        data object StatusSent : Msg
        data object StatusSendFailed : Msg
    }

    private fun State.editable() = currentSession() && !sendingActive

    private fun State.allowsSubmission(bundle: NewStatusBundle): Boolean {
        val validAudience = when (bundle.visibility) {
            StatusVisibility.UNKNOWN -> false
            StatusVisibility.DIRECT -> bundle.status == statusText && statusText.hasRecipient()
            else -> true
        }
        val validPolicy = bundle.quoteApprovalPolicy == null ||
            (quotesSupported && bundle.visibility <= StatusVisibility.UNLISTED && bundle.quoteApprovalPolicy in quotePolicies)
        if (sourceUnavailable) return false
        val validMedia = bundle.mediaIds.isEmpty() || (instanceInfoLoaded &&
            bundle.mediaIds.size <= instanceInfo.config.statuses.maxMediaAttachments && bundle.mediaIds.all { it.isNotBlank() })
        return validAudience && validPolicy && validMedia && allowsQuote(bundle) && allowsPoll(bundle)
    }

    private fun State.allowsPoll(bundle: NewStatusBundle): Boolean {
        if (bundle.pollOptions.isEmpty()) {
            return bundle.pollExpiresIn == -1L && !bundle.pollAllowMultiple && !bundle.pollHideTotals
        }
        return instanceInfoLoaded && bundle.mediaIds.isEmpty() &&
            instanceInfo.config.polls.acceptsPoll(bundle.pollOptions, bundle.pollExpiresIn)
    }

    private fun State.allowsQuote(bundle: NewStatusBundle): Boolean {
        val source = target ?: return bundle.quotedStatusId == null
        val matches = source.id.isNotBlank() && source.acct.isNotBlank() && bundle.quotedStatusId == source.id
        val audience = when (source.visibility) {
            StatusVisibility.PRIVATE -> bundle.visibility == StatusVisibility.PRIVATE
            StatusVisibility.UNLISTED, StatusVisibility.PUBLIC -> bundle.visibility < StatusVisibility.DIRECT
            else -> false
        }
        val commentOnly = bundle.mediaIds.isEmpty() && bundle.pollOptions.isEmpty()
        return matches && quotesSupported && audience && commentOnly
    }

    private fun State.recount(): State = copy(statusCharactersLeft = remaining(), insertionOverflow = 0)

    private companion object {
        val quotePolicies = setOf(null, "public", "followers", "nobody")
    }
}

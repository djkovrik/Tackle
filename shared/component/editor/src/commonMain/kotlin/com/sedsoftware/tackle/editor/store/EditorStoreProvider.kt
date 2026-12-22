package com.sedsoftware.tackle.editor.store

import com.sedsoftware.tackle.editor.extension.hasRecipient
import com.sedsoftware.tackle.domain.model.type.StatusVisibility
import com.sedsoftware.tackle.domain.model.QuoteTarget
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flowOn
import com.arkivanov.mvikotlin.core.store.Store
import com.arkivanov.mvikotlin.core.store.StoreFactory
import com.arkivanov.mvikotlin.extensions.coroutines.coroutineBootstrapper
import com.arkivanov.mvikotlin.extensions.coroutines.coroutineExecutorFactory
import com.sedsoftware.tackle.domain.StoreCreate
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
import kotlinx.datetime.Clock.System
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlin.coroutines.CoroutineContext
import kotlin.time.Duration.Companion.minutes

internal class EditorStoreProvider(
    private val storeFactory: StoreFactory,
    private val manager: EditorManager,
    private val mainContext: CoroutineContext,
    private val ioContext: CoroutineContext,
    private val initialText: String = "",
    private val target: QuoteTarget? = null,
    private val preferences: UserPreferences = UserPreferences(),
    private val currentSession: () -> Boolean = { true },
    private val today: () -> LocalDateTime = { System.now().toLocalDateTime(timeZone = TimeZone.currentSystemDefault()) },
) {
    private val todayDateTime: LocalDateTime by lazy {
        today.invoke()
    }

    @StoreCreate
    fun create(autoInit: Boolean = true): EditorStore =
        object : EditorStore, Store<Intent, State, Label> by storeFactory.create<Intent, Action, Msg, State, Label>(
            name = "EditorStore",
            initialState = State(
                statusText = initialText,
                sensitive = preferences.sensitive,
                quoteApprovalPolicy = preferences.quoteApprovalPolicy?.takeIf { it in quotePolicies },
                statusTextSelection = initialText.length to initialText.length,
            ),
            autoInit = autoInit,
            bootstrapper = coroutineBootstrapper(mainContext) {
                dispatch(Action.InitCurrentTime)
            },
            executorFactory = coroutineExecutorFactory(mainContext) {
                var observation: Job? = null
                var suggestionJob: Job? = null

                onAction<Action.InitCurrentTime> {
                    val timeZone = TimeZone.currentSystemDefault()
                    val target = todayDateTime.toInstant(timeZone).plus(SCHEDULED_POST_GAP.minutes).toLocalDateTime(timeZone)
                    dispatch(Msg.CurrentTimeLoaded(target.hour, target.minute))
                }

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

                onIntent<Intent.OnDatePickerRequested> { dispatch(Msg.DateDialogVisibilityChanged(it.show)) }

                onIntent<Intent.OnDateScheduled> { dispatch(Msg.ScheduleDateSelected(it.millis)) }

                onIntent<Intent.OnTimePickerRequested> { dispatch(Msg.TimeDialogVisibilityChanged(it.show)) }

                onIntent<Intent.OnTimeScheduled> { dispatch(Msg.ScheduleTimeSelected(it.hour, it.minute, it.formatIn24hr)) }

                onIntent<Intent.OnScheduledDateTimeReset> { dispatch(Msg.ScheduledDateTimeReset) }

                onIntent<Intent.QuoteUnavailable> { dispatch(Msg.QuoteUnavailable) }

                onIntent<Intent.OnQuotePolicySelected> {
                    if (state().sourceUnavailable) return@onIntent
                    if (state().quotesSupported && !state().sendingActive && it.policy in quotePolicies) {
                        dispatch(Msg.QuotePolicySelected(it.policy))
                    }
                }

                onIntent<Intent.SendStatus> {
                    val draft = state()
                    if (draft.sendingActive || !draft.withinLimit) return@onIntent
                    if (!draft.allowsSubmission(it.bundle)) return@onIntent
                    if (draft.remaining(it.bundle.status, it.bundle.spoilerText) < 0) return@onIntent
                    val submission = state().pendingSubmission?.takeIf { previous -> previous == it.bundle } ?: it.bundle
                    dispatch(Msg.TryToSendStatus(submission))
                    launch {
                        if (submission.hasScheduledDate) {
                            unwrap(
                                result = withContext(ioContext) { manager.sendScheduledStatus(submission) },
                                onSuccess = { status: ScheduledStatus ->
                                    dispatch(Msg.StatusSent)
                                    publish(Label.ScheduledStatusSent(status))
                                },
                                onError = { throwable: Throwable ->
                                    dispatch(Msg.StatusSendFailed)
                                    publish(Label.ErrorCaught(throwable))
                                }
                            )
                        } else {
                            unwrap(
                                result = withContext(ioContext) { manager.sendStatus(submission) },
                                onSuccess = { status: Status ->
                                    dispatch(Msg.StatusSent)
                                    publish(Label.StatusSent(status))
                                },
                                onError = { throwable: Throwable ->
                                    dispatch(Msg.StatusSendFailed)
                                    publish(Label.ErrorCaught(throwable))
                                }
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

                    is Msg.CurrentTimeLoaded -> copy(
                        scheduledHour = msg.hour,
                        scheduledMinute = msg.minute,
                        scheduledIn24hFormat = true,
                    )

                    is Msg.TextInput -> copy(
                        statusText = msg.text,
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

                    is Msg.DateDialogVisibilityChanged -> copy(
                        datePickerVisible = msg.visible,
                    )

                    is Msg.ScheduleDateSelected -> copy(
                        pendingDate = msg.millis,
                    )

                    is Msg.TimeDialogVisibilityChanged -> copy(
                        timePickerVisible = msg.visible,
                        pendingDate = pendingDate.takeIf { msg.visible },
                    )

                    is Msg.ScheduleTimeSelected -> copy(
                        scheduledDate = pendingDate ?: scheduledDate,
                        pendingDate = null,
                        scheduledHour = msg.hour,
                        scheduledMinute = msg.minute,
                        scheduledIn24hFormat = msg.formatIn24hr,
                    )

                    is Msg.ScheduledDateTimeReset -> copy(
                        scheduledDate = -1L,
                        pendingDate = null,
                        scheduledHour = -1,
                        scheduledMinute = -1,
                    )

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
                        datePickerVisible = false,
                        scheduledDate = -1L,
                        pendingDate = null,
                        timePickerVisible = false,
                        scheduledHour = -1,
                        scheduledMinute = -1,
                        scheduledIn24hFormat = true,
                    )

                    is Msg.StatusSendFailed -> copy(
                        sendingActive = false,
                    )
                }
            }
        ) {}

    private sealed interface Action {
        data object InitCurrentTime : Action
    }

    private sealed interface Msg {
        data class CachedInstanceLoaded(val instance: Instance) : Msg
        data class CurrentTimeLoaded(val hour: Int, val minute: Int) : Msg
        data class WarningChanged(val text: String) : Msg
        data class TextInput(val text: String, val selection: Pair<Int, Int>, val request: EditorInputHintRequest) : Msg
        data class EmojiSelected(val emoji: CustomEmoji) : Msg
        data object DismissHints : Msg
        data class SuggestionsLoaded(val suggestions: List<EditorInputHintItem>) : Msg
        data class InputHintSelected(val hint: EditorInputHintItem) : Msg
        data class DateDialogVisibilityChanged(val visible: Boolean) : Msg
        data class ScheduleDateSelected(val millis: Long) : Msg
        data class TimeDialogVisibilityChanged(val visible: Boolean) : Msg
        data class ScheduleTimeSelected(val hour: Int, val minute: Int, val formatIn24hr: Boolean) : Msg
        data object ScheduledDateTimeReset : Msg
        data object QuoteUnavailable : Msg
        data class QuotePolicySelected(val policy: String?) : Msg
        data class TryToSendStatus(val submission: NewStatusBundle) : Msg
        data object StatusSent : Msg
        data object StatusSendFailed : Msg
    }

    private fun State.allowsSubmission(bundle: NewStatusBundle): Boolean {
        val validAudience = when (bundle.visibility) {
            StatusVisibility.UNKNOWN -> false
            StatusVisibility.DIRECT -> bundle.status.hasRecipient()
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
        const val SCHEDULED_POST_GAP = 15
        val quotePolicies = setOf(null, "public", "followers", "nobody")
    }
}

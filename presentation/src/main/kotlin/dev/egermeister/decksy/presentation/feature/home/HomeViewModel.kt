package dev.egermeister.decksy.presentation.feature.home

import android.util.Log
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.egermeister.decksy.domain.model.training.PracticeMode
import dev.egermeister.decksy.domain.repository.BUNDLED_DECK_ID
import dev.egermeister.decksy.domain.repository.SettingsRepository
import dev.egermeister.decksy.domain.repository.TrainingRepository
import dev.egermeister.decksy.domain.time.CurrentZone
import dev.egermeister.decksy.domain.time.observeLocalDate
import dev.egermeister.decksy.presentation.mvi.BaseViewModel
import java.time.Clock
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.launch

@HiltViewModel
internal class HomeViewModel @Inject constructor(
    private val training: TrainingRepository,
    private val settings: SettingsRepository,
    private val clock: Clock,
    private val zone: CurrentZone,
) : BaseViewModel<HomeState, HomeIntent, OpenTraining>(HomeState()) {
    private var observation: Job? = null
    private var awaitingSwitchSnapshot = false

    override fun onIntent(intent: HomeIntent) {
        when (intent) {
            HomeIntent.Refresh -> observe()
            is HomeIntent.Select -> select(intent.mode)
            HomeIntent.CancelSwitch -> mutableState.value = mutableState.value.copy(pendingMode = null)
            HomeIntent.ConfirmSwitch -> mutableState.value.pendingMode?.let { select(it, confirmed = true) }
            HomeIntent.Start -> start()
            HomeIntent.Pause -> {
                observation?.cancel()
                observation = null
                mutableState.value = mutableState.value.copy(refreshing = true)
            }
        }
    }

    // Repository implementations can fail with I/O or database exceptions. Keep storage APIs out of UI.
    @OptIn(ExperimentalCoroutinesApi::class)
    @Suppress("TooGenericExceptionCaught")
    private fun observe() {
        observation?.cancel()
        observation =
            viewModelScope.launch {
                try {
                    training.observeSelectedDeck().flatMapLatest { deck ->
                        val state = mutableState.value
                        if (state.deck?.id != deck?.id) {
                            mutableState.value = state.copy(refreshing = true)
                        }
                        val id = deck?.id ?: BUNDLED_DECK_ID
                        combine(training.observeProgress(id), settings.settings, observeLocalDate(clock, zone)) {
                                progress,
                                preferences,
                                date,
                            ->
                            homeSnapshot(progress, preferences.dailyGoal, date, training.preview(id)).copy(deck = deck)
                        }
                    }.collect { snapshot ->
                        val state = mutableState.value
                        val switchingMode = state.switchingMode && !awaitingSwitchSnapshot
                        val sameDeck = snapshot.deck?.id == state.deck?.id
                        awaitingSwitchSnapshot = false
                        mutableState.value =
                            snapshot.copy(
                                pendingMode = state.pendingMode?.takeIf {
                                    sameDeck && snapshot.activeSessionId == state.activeSessionId
                                },
                                starting = state.starting,
                                switchingMode = switchingMode,
                                startFailed = sameDeck && state.startFailed,
                            )
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (error: Exception) {
                    Log.w("DecksyHome", "Could not load progress", error)
                    val state = mutableState.value
                    val switchingMode = state.switchingMode && !awaitingSwitchSnapshot
                    awaitingSwitchSnapshot = false
                    mutableState.value = state.copy(
                        loading = false,
                        failed = true,
                        switchingMode = switchingMode,
                        refreshing = false,
                    )
                }
            }
    }

    // Confirm against the observed session ID so a stale dialog cannot end a newer plan.
    @Suppress("TooGenericExceptionCaught")
    private fun select(mode: PracticeMode, confirmed: Boolean = false) {
        val state = mutableState.value
        if (state.busy || state.mode == mode) return
        if (state.activeSessionId != null && !confirmed) {
            mutableState.value = state.copy(pendingMode = mode)
            return
        }
        mutableState.value = state.copy(switchingMode = true, pendingMode = null, startFailed = false)
        viewModelScope.launch {
            try {
                training.switchMode(state.deck?.id ?: BUNDLED_DECK_ID, mode, state.activeSessionId)
                // Keep Home visible and block actions until a fresh mode and preview arrive together.
                awaitingSwitchSnapshot = true
                if (observation != null) observe()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Log.w("DecksyHome", "Could not switch practice mode", error)
                mutableState.value = mutableState.value.copy(failed = true)
            } finally {
                if (!awaitingSwitchSnapshot) {
                    mutableState.value = mutableState.value.copy(switchingMode = false)
                }
            }
        }
    }

    // A failed repository write must remain retryable; cancellation is rethrown separately.
    @Suppress("TooGenericExceptionCaught")
    private fun start() {
        val state = mutableState.value
        if (state.loading || state.failed || state.pendingMode != null) return
        if (state.busy || state.plan.isEmpty()) return
        mutableState.value = state.copy(starting = true, startFailed = false)
        viewModelScope.launch {
            try {
                val session = training.start(state.deck?.id ?: BUNDLED_DECK_ID)
                if (session == null) {
                    observe()
                } else {
                    // Home can pause before Room emits the new session and resume before the next refresh.
                    mutableState.value = mutableState.value.copy(activeSessionId = session.id)
                    effectChannel.send(OpenTraining(session.id))
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Log.w("DecksyHome", "Could not start session", error)
                mutableState.value = mutableState.value.copy(startFailed = true)
            } finally {
                mutableState.value = mutableState.value.copy(starting = false)
            }
        }
    }
}

package dev.egermeister.decksy.presentation.feature.home

import android.util.Log
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.egermeister.decksy.domain.CurrentZone
import dev.egermeister.decksy.domain.SettingsRepository
import dev.egermeister.decksy.domain.TrainingRepository
import dev.egermeister.decksy.presentation.mvi.BaseViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.Duration
import javax.inject.Inject

sealed interface HomeIntent {
    data object Refresh : HomeIntent

    data object Start : HomeIntent
}

data class OpenTraining(
    val sessionId: String,
)

@HiltViewModel
class HomeViewModel
    @Inject
    constructor(
        private val training: TrainingRepository,
        private val settings: SettingsRepository,
        private val clock: Clock,
        private val zone: CurrentZone,
    ) : BaseViewModel<HomeState, HomeIntent, OpenTraining>(HomeState()) {
        private var observation: Job? = null

        override fun onIntent(intent: HomeIntent) {
            when (intent) {
                HomeIntent.Refresh -> observe()
                HomeIntent.Start -> start()
            }
        }

        // Repository implementations can fail with I/O or database exceptions. Keep storage APIs out of UI.
        @Suppress("TooGenericExceptionCaught")
        private fun observe() {
            observation?.cancel()
            observation =
                viewModelScope.launch {
                    try {
                        combine(training.observeProgress(DECK_ID), settings.settings, ticks()) {
                            progress,
                            preferences,
                            date,
                            ->
                            homeSnapshot(progress, preferences.dailyGoal, date, training.preview(DECK_ID))
                        }.collect { snapshot ->
                            mutableState.value =
                                snapshot.copy(
                                    starting = mutableState.value.starting,
                                    startFailed = mutableState.value.startFailed,
                                )
                        }
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (error: Exception) {
                        Log.w("DecksyHome", "Could not load progress", error)
                        mutableState.value = mutableState.value.copy(loading = false, failed = true)
                    }
                }
        }

        // A failed repository write must remain retryable; cancellation is rethrown separately.
        @Suppress("TooGenericExceptionCaught")
        private fun start() {
            val state = mutableState.value
            if (state.loading || state.failed) return
            if (state.starting || state.plan.isEmpty()) return
            mutableState.value = state.copy(starting = true, startFailed = false)
            viewModelScope.launch {
                try {
                    val session = training.start(DECK_ID)
                    if (session == null) {
                        observe()
                    } else {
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

        private fun ticks() =
            flow {
                while (true) {
                    val now = clock.instant()
                    val currentZone = zone.get()
                    val date = now.atZone(currentZone).toLocalDate()
                    emit(date)
                    val midnight = date.plusDays(1).atStartOfDay(currentZone).toInstant()
                    delay(Duration.between(now, midnight).toMillis().coerceIn(1, POLL_MILLIS))
                }
            }

        private companion object {
            const val DECK_ID = "decksy.everyday-english.en-ru"
            const val POLL_MILLIS = 60_000L
        }
    }

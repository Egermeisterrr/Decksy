package dev.egermeister.decksy.presentation.feature.settings

import android.util.Log
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.egermeister.decksy.domain.repository.SettingsRepository
import dev.egermeister.decksy.domain.repository.TrainingRepository
import dev.egermeister.decksy.domain.settings.SettingsWriteGuard
import dev.egermeister.decksy.domain.time.CurrentZone
import dev.egermeister.decksy.domain.time.observeLocalDate
import dev.egermeister.decksy.presentation.mvi.BaseViewModel
import java.time.Clock
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.launch

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
@HiltViewModel
@Suppress("TooGenericExceptionCaught") // Storage failures include Room and DataStore errors.
internal class SettingsViewModel @Inject constructor(
    private val repository: SettingsRepository,
    private val training: TrainingRepository,
    private val clock: Clock,
    private val zone: CurrentZone,
    private val writeGuard: SettingsWriteGuard = SettingsWriteGuard(),
) : BaseViewModel<SettingsState, SettingsIntent, Unit>(SettingsState()) {
    private val intents = Channel<Pair<SettingsIntent, CompletableDeferred<Unit>>>(Channel.BUFFERED)

    // Drain already accepted writes after the navigation entry is removed; close ends the worker.
    private val writes = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var observation: Job? = null

    init {
        observe()
        writes.launch {
            try {
                for ((intent, ticket) in intents) {
                    try {
                        writeGuard.awaitTurn(ticket)
                        save(intent)
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (error: Exception) {
                        Log.w("DecksySettings", "Could not save settings", error)
                        writeGuard.reportWriteFailure()
                    } finally {
                        writeGuard.finishWrite(ticket)
                    }
                }
            } finally {
                intents.close()
                while (true) {
                    val remaining = intents.tryReceive().getOrNull() ?: break
                    writeGuard.finishWrite(remaining.second)
                    writeGuard.reportWriteFailure()
                }
                writes.cancel()
            }
        }
    }

    private fun observe() {
        observation?.cancel()
        observation =
            viewModelScope.launch {
                val days = observeLocalDate(clock, zone).flatMapLatest { date -> training.observeDay(date) }
                combine(repository.settings, days) { settings, day ->
                    SettingsState(settings, day != null && day.count > 0 && day.goal != settings.dailyGoal)
                }.catch { error ->
                    if (error is CancellationException) throw error
                    Log.w("DecksySettings", "Could not read settings", error)
                    mutableState.value = mutableState.value.copy(readFailed = true)
                }.collect { mutableState.value = it }
            }
    }

    override fun onCleared() {
        intents.close()
        super.onCleared()
    }

    override fun onIntent(intent: SettingsIntent) {
        if (intent == SettingsIntent.Refresh) {
            observe()
        } else {
            val ticket = writeGuard.acceptWrite()
            if (intents.trySend(intent to ticket).isFailure) {
                writeGuard.finishWrite(ticket)
                writeGuard.reportWriteFailure()
            }
        }
    }

    private suspend fun save(intent: SettingsIntent) {
        when (intent) {
            SettingsIntent.Refresh -> Unit
            is SettingsIntent.Goal -> repository.setDailyGoal(intent.value)
            is SettingsIntent.Reminder -> repository.setReminderEnabled(intent.enabled)
            is SettingsIntent.Time -> repository.setReminderTime(intent.value)
            is SettingsIntent.Pronunciation -> repository.setAutoPronunciation(intent.enabled)
            is SettingsIntent.Theme -> repository.setTheme(intent.value)
            is SettingsIntent.Complete -> repository.completeOnboarding(intent.goal, intent.enabled, intent.time)
        }
    }
}

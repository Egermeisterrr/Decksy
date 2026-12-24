package dev.egermeister.decksy.presentation.navigation

import android.util.Log
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.egermeister.decksy.domain.reminder.ReminderScheduler
import dev.egermeister.decksy.domain.repository.DeckImportException
import dev.egermeister.decksy.domain.repository.DeckRepository
import dev.egermeister.decksy.domain.repository.SettingsRepository
import dev.egermeister.decksy.domain.settings.SettingsWriteGuard
import dev.egermeister.decksy.presentation.mvi.BaseViewModel
import java.io.IOException
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

@HiltViewModel
internal class ShellViewModel @Inject constructor(
    private val settings: SettingsRepository,
    private val decks: DeckRepository,
    private val writeGuard: SettingsWriteGuard = SettingsWriteGuard(),
    private val reminders: ReminderScheduler = ReminderScheduler {},
) : BaseViewModel<ShellState, ShellIntent, Unit>(ShellState()) {
    private var importing = false
    private var settingsJob: Job? = null

    init {
        onIntent(ShellIntent.RETRY)
        viewModelScope.launch {
            writeGuard.writeFailed.collect { failed ->
                mutableState.value = mutableState.value.copy(settingsWriteFailed = failed)
            }
        }
    }

    private fun observeSettings() {
        settingsJob?.cancel()
        settingsJob =
            viewModelScope.launch {
                try {
                    settings.settings.collect {
                        mutableState.value = mutableState.value.copy(settings = it, settingsReadFailed = false)
                    }
                } catch (error: IOException) {
                    Log.w("DecksyShell", "Could not read settings", error)
                    mutableState.value = mutableState.value.copy(settingsReadFailed = true)
                }
            }
    }

    override fun onIntent(intent: ShellIntent) {
        when (intent) {
            ShellIntent.RETRY -> retry()
            ShellIntent.DISMISS_WRITE_FAILURE -> writeGuard.dismissWriteFailure()
            ShellIntent.RECONCILE_REMINDERS -> {
                val state = mutableState.value
                if (state.settings != null && !state.settingsReadFailed) {
                    viewModelScope.launch { reminders.reconcile() }
                }
            }
        }
    }

    private fun retry() {
        observeSettings()
        if (importing) return
        importing = true
        viewModelScope.launch {
            mutableState.value = mutableState.value.copy(deckStatus = DeckStatus.LOADING)
            try {
                decks.importBundledDeck()
                mutableState.value = mutableState.value.copy(deckStatus = DeckStatus.AVAILABLE)
            } catch (error: DeckImportException) {
                Log.w("DecksyShell", "Bundled deck import failed", error)
                mutableState.value = mutableState.value.copy(deckStatus = DeckStatus.FAILED)
            } finally {
                importing = false
            }
        }
    }
}

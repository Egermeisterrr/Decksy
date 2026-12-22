package dev.egermeister.decksy.presentation.navigation

import android.util.Log
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.egermeister.decksy.domain.DeckImportException
import dev.egermeister.decksy.domain.DeckRepository
import dev.egermeister.decksy.domain.SettingsRepository
import dev.egermeister.decksy.domain.StudySettings
import dev.egermeister.decksy.presentation.mvi.BaseViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.io.IOException
import javax.inject.Inject

data class ShellState(
    val settings: StudySettings? = null,
    val deckAvailable: Boolean? = null,
    val settingsReadFailed: Boolean = false,
)

enum class ShellIntent { RETRY }

@HiltViewModel
class ShellViewModel
    @Inject
    constructor(
        private val settings: SettingsRepository,
        private val decks: DeckRepository,
    ) : BaseViewModel<ShellState, ShellIntent, Unit>(ShellState()) {
        private var importing = false
        private var settingsJob: Job? = null

        init {
            onIntent(ShellIntent.RETRY)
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
            observeSettings()
            if (importing) return
            importing = true
            viewModelScope.launch {
                mutableState.value = mutableState.value.copy(deckAvailable = null)
                try {
                    decks.importBundledDeck()
                    mutableState.value = mutableState.value.copy(deckAvailable = true)
                } catch (error: DeckImportException) {
                    Log.w("DecksyShell", "Bundled deck import failed", error)
                    mutableState.value = mutableState.value.copy(deckAvailable = false)
                } finally {
                    importing = false
                }
            }
        }
    }

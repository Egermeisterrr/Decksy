package dev.egermeister.decksy.presentation.navigation

import dev.egermeister.decksy.domain.model.settings.StudySettings

internal data class ShellState(
    val settings: StudySettings? = null,
    val deckStatus: DeckStatus = DeckStatus.LOADING,
    val settingsReadFailed: Boolean = false,
    val settingsWriteFailed: Boolean = false,
) {
    val deckAvailable: Boolean? get() = when (deckStatus) {
        DeckStatus.LOADING -> null
        DeckStatus.AVAILABLE -> true
        DeckStatus.FAILED -> false
    }
}

internal enum class DeckStatus { LOADING, AVAILABLE, FAILED }

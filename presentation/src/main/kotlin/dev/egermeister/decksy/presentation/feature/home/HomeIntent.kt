package dev.egermeister.decksy.presentation.feature.home

import dev.egermeister.decksy.domain.model.training.PracticeMode
internal sealed interface HomeIntent {
    data class Select(val mode: PracticeMode) : HomeIntent

    data object ConfirmSwitch : HomeIntent

    data object CancelSwitch : HomeIntent

    data object Refresh : HomeIntent

    data object Start : HomeIntent

    data object Pause : HomeIntent
}

package dev.egermeister.decksy.presentation.feature.home

internal sealed interface HomeIntent {
    data object Refresh : HomeIntent

    data object Start : HomeIntent

    data object Pause : HomeIntent
}

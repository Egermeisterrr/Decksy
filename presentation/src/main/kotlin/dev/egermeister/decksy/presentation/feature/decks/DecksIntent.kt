package dev.egermeister.decksy.presentation.feature.decks

import dev.egermeister.decksy.domain.model.deck.ExcludedCard

internal sealed interface DecksIntent {
    data class Load(val deckId: String?, val addCard: Boolean = false) : DecksIntent
    data class Select(val deckId: String) : DecksIntent
    data class Restore(val entry: ExcludedCard) : DecksIntent
    data class ShowDialog(val dialog: DeckDialog) : DecksIntent
    data object Confirm : DecksIntent
    data object Dismiss : DecksIntent
    data object Retry : DecksIntent
}

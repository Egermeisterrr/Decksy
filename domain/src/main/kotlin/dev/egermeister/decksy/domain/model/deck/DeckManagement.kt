package dev.egermeister.decksy.domain.model.deck

import dev.egermeister.decksy.domain.model.training.Direction

data class DeckOverview(val deck: Deck, val seen: Int, val total: Int, val selected: Boolean)

data class ExcludedCard(val card: DeckCard, val direction: Direction)

data class CardText(
    val term: String,
    val translation: String,
    val example: String = "",
    val reverseHint: String = "",
) {
    val valid: Boolean get() = term.isNotBlank() && translation.isNotBlank()
}

sealed interface CardChange {
    val cardId: String

    /** Reuse the same ID when retrying a draft, including after process recreation. */
    data class Create(override val cardId: String, val text: CardText) : CardChange

    data class Edit(override val cardId: String, val text: CardText) : CardChange

    data class Delete(override val cardId: String) : CardChange
}

sealed interface CardChangeResult {
    data object Saved : CardChangeResult
    data object Unavailable : CardChangeResult
    data class ConfirmEndSession(val sessionId: String) : CardChangeResult
}

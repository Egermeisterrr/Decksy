package dev.egermeister.decksy.presentation.feature.decks

import dev.egermeister.decksy.domain.model.deck.CardChange
import dev.egermeister.decksy.domain.model.deck.CardText
import dev.egermeister.decksy.domain.model.deck.Deck
import dev.egermeister.decksy.domain.model.deck.DeckCard
import dev.egermeister.decksy.domain.model.deck.DeckOverview
import dev.egermeister.decksy.domain.model.deck.ExcludedCard

internal data class DecksState(
    val decks: List<DeckOverview> = emptyList(),
    val details: DeckDetails? = null,
    val dialog: DeckDialog? = null,
    val loading: Boolean = true,
    val readFailed: Boolean = false,
    val writeFailed: Boolean = false,
    val busy: Boolean = false,
)

internal data class DeckDetails(val deck: Deck?, val cards: List<DeckCard>, val excluded: List<ExcludedCard>)

internal sealed interface DeckDialog {
    data class Name(val name: String = "", val renaming: Boolean = false) : DeckDialog
    data class EditCard(
        val card: DeckCard? = null,
        val text: CardText = card?.editableText() ?: CardText("", ""),
    ) : DeckDialog
    data class DeleteCard(val card: DeckCard, val previous: EditCard) : DeckDialog
    data class DeleteDeck(val deck: Deck) : DeckDialog

    data class EndSession(
        val change: CardChange,
        val sessionId: String,
        val previous: DeckDialog,
    ) : DeckDialog
}

internal sealed interface DeckDestination {
    data object Back : DeckDestination
    data class Details(val deckId: String) : DeckDestination
}

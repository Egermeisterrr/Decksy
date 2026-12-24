package dev.egermeister.decksy.domain.repository

import dev.egermeister.decksy.domain.model.deck.Deck
import dev.egermeister.decksy.domain.model.deck.DeckCard
import kotlinx.coroutines.flow.Flow

interface DeckRepository {
    /** Imports a newer bundled version atomically and returns the currently stored deck. */
    suspend fun importBundledDeck(): Deck

    /** Observes the current cards in learning order. Retired cards are kept for stored references. */
    fun observeCards(deckId: String): Flow<List<DeckCard>>
}

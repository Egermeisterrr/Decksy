package dev.egermeister.decksy.domain.repository

import dev.egermeister.decksy.domain.model.deck.CardChange
import dev.egermeister.decksy.domain.model.deck.CardChangeResult
import dev.egermeister.decksy.domain.model.deck.Deck
import dev.egermeister.decksy.domain.model.deck.DeckOverview
import dev.egermeister.decksy.domain.model.deck.ExcludedCard
import dev.egermeister.decksy.domain.model.training.Direction
import kotlinx.coroutines.flow.Flow

interface DeckManagementRepository {
    fun observeDecks(): Flow<List<DeckOverview>>

    fun observeDeck(deckId: String): Flow<Deck?>

    fun observeExcluded(deckId: String): Flow<List<ExcludedCard>>

    suspend fun select(deckId: String): Boolean

    suspend fun restore(deckId: String, cardId: String, direction: Direction): Boolean

    suspend fun create(name: String): String

    suspend fun rename(deckId: String, name: String): Boolean

    suspend fun delete(deckId: String): Boolean

    suspend fun changeCard(deckId: String, change: CardChange, confirmedSessionId: String? = null): CardChangeResult
}

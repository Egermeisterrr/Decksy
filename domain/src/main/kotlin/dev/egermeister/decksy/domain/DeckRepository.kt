package dev.egermeister.decksy.domain

import kotlinx.coroutines.flow.Flow

data class Deck(
    val id: String,
    val version: Int,
    val name: String,
    val sourceLanguage: String,
    val targetLanguage: String,
)

data class DeckCard(
    val id: String,
    val term: String,
    val translation: String,
    val example: String,
    val highlight: String,
    val partOfSpeech: String,
    val level: String,
)

class DeckImportException(
    cause: Throwable,
) : Exception("Could not import the bundled deck", cause)

interface DeckRepository {
    /** Imports a newer bundled version atomically and returns the currently stored deck. */
    suspend fun importBundledDeck(): Deck

    /** Observes the current cards in learning order. Retired cards are kept for stored references. */
    fun observeCards(deckId: String): Flow<List<DeckCard>>
}

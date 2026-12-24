package dev.egermeister.decksy.data.source.deck

internal fun interface DeckSource {
    suspend fun read(): String
}

package dev.egermeister.decksy.domain.model.deck

data class DeckCard(
    val id: String,
    val term: String,
    val translation: String,
    val example: String,
    val highlight: String,
    val partOfSpeech: String,
    val level: String,
    val reverseHint: String? = null,
)

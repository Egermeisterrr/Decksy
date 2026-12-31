package dev.egermeister.decksy.domain.model.deck

data class Deck(
    val id: String,
    val version: Int,
    val name: String,
    val sourceLanguage: String,
    val targetLanguage: String,
    val personal: Boolean = false,
)

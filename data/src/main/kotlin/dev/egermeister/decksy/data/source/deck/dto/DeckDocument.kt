package dev.egermeister.decksy.data.source.deck.dto

import kotlinx.serialization.Serializable

@Serializable
internal data class DeckDocument(
    val schemaVersion: Int,
    val deckId: String,
    val version: Int,
    val name: String,
    val sourceLanguage: String,
    val targetLanguage: String,
    val cards: List<CardDocument>,
)

package dev.egermeister.decksy.data.source.deck.dto

import dev.egermeister.decksy.data.local.entity.CardEntity
import kotlinx.serialization.Serializable

@Serializable
internal data class CardDocument(
    val id: String,
    val term: String,
    val translation: String,
    val example: String,
    val highlight: String,
    val partOfSpeech: String,
    val level: String,
    val reverseHint: String? = null,
) {
    fun toEntity(deckId: String, ordinal: Int): CardEntity = CardEntity(
        deckId,
        id,
        term,
        translation,
        example,
        highlight,
        partOfSpeech,
        level,
        ordinal,
        reverseHint = reverseHint,
    )
}

package dev.egermeister.decksy.data.source.deck

import dev.egermeister.decksy.data.local.entity.CardEntity
import dev.egermeister.decksy.data.local.entity.DeckEntity

internal data class DecodedDeck(
    val deck: DeckEntity,
    val cards: List<CardEntity>,
)

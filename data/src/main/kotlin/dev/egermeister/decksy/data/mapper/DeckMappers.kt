package dev.egermeister.decksy.data.mapper

import dev.egermeister.decksy.data.local.entity.CardEntity
import dev.egermeister.decksy.data.local.entity.DeckEntity
import dev.egermeister.decksy.domain.model.deck.Deck
import dev.egermeister.decksy.domain.model.deck.DeckCard

internal fun DeckEntity.toDomain() = Deck(deckId, contentVersion, name, sourceLanguage, targetLanguage, personal)

internal fun CardEntity.toDomain() =
    DeckCard(cardId, term, translation, example, highlight, partOfSpeech, level, reverseHint)

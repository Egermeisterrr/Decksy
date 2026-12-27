package dev.egermeister.decksy.domain.model.training

data class PlannedCard(
    val cardId: String,
    val originallyNew: Boolean,
    val direction: Direction = Direction.EN_TO_RU,
)
